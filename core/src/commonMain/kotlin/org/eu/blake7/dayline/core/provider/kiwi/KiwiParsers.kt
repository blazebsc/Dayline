package org.eu.blake7.dayline.core.provider.kiwi

import kotlinx.datetime.LocalDate
import org.eu.blake7.dayline.core.model.AbsenceForm
import org.eu.blake7.dayline.core.model.AbsenceTypeOption
import org.eu.blake7.dayline.core.model.CalendarEvent
import org.eu.blake7.dayline.core.model.CalendarMonth
import org.eu.blake7.dayline.core.model.EventKind
import org.eu.blake7.dayline.core.model.FormField
import org.eu.blake7.dayline.core.model.FormSection
import org.eu.blake7.dayline.core.model.MonthRef
import org.eu.blake7.dayline.core.model.PortalForm
import org.eu.blake7.dayline.core.model.PortalFormPage
import org.eu.blake7.dayline.core.model.PortalBlock
import org.eu.blake7.dayline.core.model.PortalCell
import org.eu.blake7.dayline.core.model.NceaResultGroup
import org.eu.blake7.dayline.core.model.NceaResultSection
import org.eu.blake7.dayline.core.model.NceaStandard
import org.eu.blake7.dayline.core.model.NceaYearSummary
import org.eu.blake7.dayline.core.model.Student
import org.eu.blake7.dayline.core.model.TimetableDay
import org.eu.blake7.dayline.core.model.TimetableSlot
import org.eu.blake7.dayline.core.model.TimetableWeek
import org.eu.blake7.dayline.core.provider.Xml

/**
 * Parsers for the school.kiwi portal's server-rendered pages. Structure verified
 * against a live Freyberg student session (December 2026); every lookup is defensive
 * because the pages are an unofficial contract.
 */

/**
 * `/attendance` (and `/attendance/week/{n}`): the week's timetable with attendance
 * codes. Day blocks are `div.tt-day-YYYY-MM-DD`; period blocks inside carry the
 * period name (h6), start time (small.text-muted), class code (strong.b-block),
 * attendance icon, and trailing smalls for teacher then room. Breaks carry the class
 * "non-period" and no class code, and are dropped.
 */
internal fun parseAttendancePage(html: String): TimetableWeek {
    val root = Xml.parse(html)

    // Day names live in header divs sharing the tt-day-<date> class of their day.
    val dayNames = mutableMapOf<String, String>()
    root.allWithClass("calendar-dayname").forEach { heading ->
        val date = heading.ancestors()
            .firstNotNullOfOrNull { el ->
                Regex("tt-day-(\\d{4}-\\d{2}-\\d{2})").find(el.attr("class") ?: "")?.groupValues?.get(1)
            }
        if (date != null) dayNames[date] = heading.allText().trim()
    }
    val headings = root.allWithClass("calendar-dayname")
        .map { it.allText().trim() }

    val days = root.allWithClass("tt-day-wrap").mapNotNull { wrap ->
        val dateText = Regex("tt-day-(\\d{4}-\\d{2}-\\d{2})").find(wrap.attr("class") ?: "")?.groupValues?.get(1)
            ?: return@mapNotNull null
        val date = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: return@mapNotNull null
        val slots = wrap.allWithClass("calendar-day").mapNotNull { block ->
            if (block.hasClass("non-period")) return@mapNotNull null
            val subject = block.firstWithClass("b-block")?.allText()?.trim().orEmpty()
            if (subject.isEmpty()) return@mapNotNull null
            // smalls: [time (text-muted), teacher, room]; teacher is often blank.
            val plainSmalls = block.all(tag = "small")
                .filter { !it.hasClass("text-muted") }
                .map { it.allText().trim() }
            TimetableSlot(
                date = date,
                period = block.first(tag = "h6")?.allText()?.trim().orEmpty(),
                startTime = block.firstWithClass("text-muted")?.allText()?.trim()
                    ?.let { parseAmPmMinutes(it)?.let { m -> formatMinutes(m) } },
                subject = subject,
                room = plainSmalls.lastOrNull()?.takeIf { it.isNotBlank() },
                teacher = plainSmalls.dropLast(1).lastOrNull()?.takeIf { it.isNotBlank() },
                attendanceCode = block.firstWithClass("attendance-icon")?.allText()?.trim()
                    ?.takeIf { it.isNotBlank() },
            )
        }
        TimetableDay(date = date, dayName = dayNames[dateText] ?: dateText, slots = slots)
    }.sortedBy { it.date }

    // The grid renders day names in column headers whose link to the date columns is
    // structural only. When the date-keyed lookup found nothing, pair them by column
    // order: both lists run Monday to Friday in document order.
    val namedDays = if (dayNames.isEmpty() && headings.size == days.size) {
        days.zip(headings) { day, name -> day.copy(dayName = name.ifEmpty { day.dayName }) }
    } else {
        days
    }

    val currentWeek = Regex("Week (\\d+)").find(root.allText())?.groupValues?.get(1)?.toIntOrNull()
    val linkedWeeks = root.all(tag = "a")
        .mapNotNull {
            Regex("attendance/week/(\\d+)").find(it.attr("href") ?: "")?.groupValues?.get(1)?.toIntOrNull()
        }
        .toSet().sorted()
    return TimetableWeek(
        weekNumber = currentWeek,
        prevWeek = linkedWeeks.lastOrNull { it < (currentWeek ?: Int.MAX_VALUE) },
        nextWeek = linkedWeeks.firstOrNull { it > (currentWeek ?: 0) },
        days = namedDays,
        students = parseStudents(root),
        accountName = parseAccountName(root),
    )
}

/** The account menu's first header carries the logged-in name in a `strong`. */
internal fun parseAccountName(root: org.eu.blake7.dayline.core.provider.XmlElement): String? =
    root.allWithClass("dropdown-header")
        .firstOrNull { it.first(tag = "strong") != null }
        ?.first(tag = "strong")?.allText()?.trim()?.ifEmpty { null }

/**
 * The account menu's "Profile Switcher": one `button.dropdown-item[data-href]` per
 * child the session can view, the active one carrying `active disabled` and a
 * token-less data-href. Switching is a plain GET of the sibling's data-href
 * (verified live, December 2026: `window.location = data-href` flips the session).
 * Only the no-auth-required path is used; password-gated switches stay in the portal.
 */
internal fun parseStudents(root: org.eu.blake7.dayline.core.provider.XmlElement): List<Student> {
    val header = root.allWithClass("dropdown-header")
        .firstOrNull { it.allText().trim().equals("Profile Switcher", ignoreCase = true) }
        ?: return emptyList()
    val menu = header.parent ?: return emptyList()
    val afterHeader = menu.children.indexOf(header) + 1
    return menu.children.drop(afterHeader)
        .filter { it.tag == "button" && it.hasClass("dropdown-item") && it.attr("data-href") != null }
        .map { button ->
            Student(
                name = button.allText().trim(),
                active = button.hasClass("active"),
                switchUrl = if (button.hasClass("active")) null else button.attr("data-href"),
            )
        }
}

/**
 * `/results_summary`: the credit summary is the table whose header row reads
 * Year Sat / NA / A / M / E / Total Credits / Total Attempted, one row per year. The
 * year cell may be a th row header, so cells are read as td-or-th.
 */
internal fun parseNceaSummary(html: String): List<NceaYearSummary> {
    val root = Xml.parse(html)
    return root.all(tag = "table").flatMap { table ->
        val rows = table.all(tag = "tr")
        val head = rows.firstOrNull() ?: return@flatMap emptyList()
        val headers = head.children.map { it.allText().trim().lowercase() }
        if (!headers.contains("year sat") || !headers.contains("total credits")) {
            return@flatMap emptyList()
        }
        rows.drop(1).mapNotNull { row ->
            val cells = row.children
                .filter { it.tag == "td" || it.tag == "th" }
                .map { it.allText().trim() }
            val year = cells.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
            fun cell(index: Int) = cells.getOrNull(index + 1)?.toIntOrNull() ?: 0
            NceaYearSummary(
                year = year,
                notAchieved = cell(0),
                achieved = cell(1),
                merit = cell(2),
                excellence = cell(3),
                totalCredits = cell(4),
                totalAttempted = cell(5),
            )
        }
    }
}

/**
 * `/results_list`: rows inside `table.sk_table`. Section rows carry a
 * `th.results-section-level` ("NCEA Level: 1") plus a "N credits earned" header;
 * group header rows are plain `tr.sk_thead` (a class code or topic, e.g. "10CM");
 * standard rows hold `result_title` (a kbd grade letter and `<b>CODE - Name</b>`),
 * `result-credits` ("10 credits") and `result-value` ("Achieved"). Structure verified
 * against a live session, December 2026.
 */
/**
 * The `result-value` cell: NCEA standards hold one grade ("Achieved"), school
 * assessments stack per-report grades whose texts arrive concatenated
 * ("Mid YearConsolidatingEnd YearEmerging"). Split at lowercase→uppercase joins
 * and separate the parts; single grades have no such join and pass through.
 */
internal fun resultValueText(cell: org.eu.blake7.dayline.core.provider.XmlElement): String =
    Regex("(?<=[a-z])(?=[A-Z])").split(cell.allText().trim())
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString(" · ")

internal fun parseResultsList(html: String): List<NceaResultSection> {
    val root = Xml.parse(html)
    val sections = mutableListOf<NceaResultSection>()
    var level: String? = null
    var credits: Int? = null
    var groups = mutableListOf<NceaResultGroup>()
    var groupName: String? = null
    var groupStandards = mutableListOf<NceaStandard>()

    fun flushGroup() {
        val name = groupName ?: return
        if (level != null) groups.add(NceaResultGroup(name, groupStandards.toList()))
        groupName = null
        groupStandards = mutableListOf()
    }

    fun flushSection() {
        flushGroup()
        val l = level ?: return
        sections.add(NceaResultSection(level = l, creditsEarned = credits, groups = groups.toList()))
        level = null
        credits = null
        groups = mutableListOf()
    }

    for (row in root.all(tag = "tr")) {
        val sectionHeader = row.children.firstOrNull { it.tag == "th" && it.hasClass("results-section-level") }
        if (sectionHeader != null) {
            flushSection()
            level = sectionHeader.allText().trim()
            credits = row.children.firstOrNull { it.hasClass("results-section-header") }
                ?.allText()
                ?.let { Regex("(\\d+) credits? earned").find(it)?.groupValues?.get(1)?.toIntOrNull() }
            continue
        }
        val titleCell = row.children.firstOrNull { it.hasClass("result_title") }
        if (titleCell != null) {
            if (level == null) continue
            val bold = titleCell.first(tag = "b")?.allText()?.trim().orEmpty()
            // "US 32406 - Apply mathematics and statistics…" → code and name
            val parts = bold.split(" - ", limit = 2)
            groupStandards.add(
                NceaStandard(
                    id = parts.getOrNull(0)?.trim().orEmpty(),
                    name = parts.getOrNull(1)?.trim() ?: bold,
                    credits = row.children.firstOrNull { it.hasClass("result-credits") }
                        ?.allText()
                        ?.let { Regex("(\\d+)").find(it)?.groupValues?.get(1)?.toIntOrNull() }
                        ?: 0,
                    result = row.children.firstOrNull { it.hasClass("result-value") }
                        ?.let(::resultValueText).orEmpty(),
                    grade = titleCell.first(tag = "kbd")?.allText()?.trim()?.ifEmpty { null },
                ),
            )
            continue
        }
        val groupHeader = row.children.firstOrNull { it.tag == "th" && !it.hasClass("results-section-header") }
        if (groupHeader != null && level != null) {
            flushGroup()
            groupName = groupHeader.allText().trim()
        }
    }
    flushSection()
    return sections
}

/**
 * `/student_details`: a definition table of the student's own data (NSN, names,
 * dates, contact). Parsed generically: every row's first cell is the label, the
 * rest join into the value. Rows without both a label and a value are dropped,
 * so page chrome (navigation tables, empty cells) never reaches the UI.
 */
internal fun parseStudentDetails(html: String): List<Pair<String, String>> {
    val root = Xml.parse(html)
    return root.all(tag = "tr")
        .mapNotNull { row ->
            val cells = row.all(tag = "th") + row.all(tag = "td")
            val label = cells.firstOrNull()?.allText()?.trim().orEmpty()
            val value = cells.drop(1).mapNotNull { it.allText().trim().takeIf(String::isNotEmpty) }
                .joinToString(" · ")
            if (label.isEmpty() || value.isEmpty() || label.length > 40) return@mapNotNull null
            label to value
        }
        .distinctBy { it.first }
}

/**
 * Any portal page as ordered native blocks: headings, standalone text, links and
 * tables, walked in document order. This is how pages without a purpose-built
 * parser (reports, finances, medical and caregiver details, groups, awards) go
 * native without hand-writing a parser per page.
 */
internal fun parsePortalBlocks(html: String): List<PortalBlock> {
    val root = Xml.parse(html)
    val out = mutableListOf<PortalBlock>()
    collectBlocks(root, out, stopAt = null)
    return out
}

/**
 * Document-order block collection. With [stopAt] set, collection stops at that
 * element: the generic form parser uses it to split page intro from the form.
 * Returns true when it stopped.
 */
private fun collectBlocks(
    el: org.eu.blake7.dayline.core.provider.XmlElement,
    out: MutableList<PortalBlock>,
    stopAt: org.eu.blake7.dayline.core.provider.XmlElement?,
): Boolean {
    if (el === stopAt) return true
    when (el.tag) {
        "script", "style", "nav", "head", "header", "footer" -> return false
        "h1", "h2", "h3", "h4", "h5" -> {
            val t = el.allText().trim()
            if (t.isNotEmpty()) out.add(PortalBlock.Heading(t))
            return false
        }
        "table" -> {
            collectTable(el, out)
            return false
        }
        "a" -> {
            val href = el.attr("href")
            val t = el.allText().trim()
            if (!href.isNullOrEmpty() && t.isNotEmpty()) {
                out.add(PortalBlock.Link(t, href))
                return false
            }
        }
    }
    // Hidden Bootstrap modals (the password-gated child switch) are not page content.
    val cls = el.attr("class") ?: ""
    if (cls.contains("modal") || cls.split(Regex("\\s+")).contains("d-none")) return false
    // A container's own text (report titles, notes) is content; keep it in order.
    el.text.trim().takeIf { it.length > 2 }?.let { out.add(PortalBlock.Text(it)) }
    for (child in el.children) {
        if (collectBlocks(child, out, stopAt)) return true
    }
    return false
}

/**
 * Any portal page split at its form: content before the form as blocks, plus the
 * form parsed generically. Pages with no form (course selection out of season)
 * return the whole page as blocks and a null form. The portal's forms all carry
 * the session CSRF hidden input, which is how the form is found; the absence
 * form keeps its dedicated parser and screen.
 */
internal fun parsePortalFormPage(html: String): PortalFormPage {
    val root = Xml.parse(html)
    // The password-gated child switch is a modal form riding on every page; the
    // page's own form is the first CSRF form outside any modal.
    val formEl = root.all(tag = "form").firstOrNull { f ->
        f.ancestors().none { (it.attr("class") ?: "").contains("modal") } &&
            f.all(tag = "input").any {
                (it.attr("name") ?: "").startsWith("sk") && it.attr("type") == "hidden"
            }
    }
    if (formEl == null) return PortalFormPage(parsePortalBlocks(html), null)
    val intro = mutableListOf<PortalBlock>()
    collectBlocks(root, intro, stopAt = formEl)
    return PortalFormPage(intro, parsePortalForm(formEl))
}

private fun humanize(raw: String): String =
    raw.replace(Regex("([a-z0-9])([A-Z])"), "$1 $2")
        .split(Regex("[^A-Za-z0-9]+"))
        .filter { it.isNotEmpty() }
        .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }

private fun parsePortalForm(form: org.eu.blake7.dayline.core.provider.XmlElement): PortalForm {
    val labelsByFor = form.all(tag = "label").mapNotNull { l ->
        val forId = l.attr("for") ?: return@mapNotNull null
        val text = l.allText().trim().removeSuffix("*").trim()
        if (forId.isEmpty() || text.isEmpty()) null else forId to text
    }.toMap()

    fun cleanLabel(text: String): String = text.removeSuffix("*").trim()

    fun labelFor(el: org.eu.blake7.dayline.core.provider.XmlElement): String {
        val id = el.attr("id") ?: ""
        if (id.isNotEmpty()) labelsByFor[id]?.let { return it }
        el.ancestors().firstOrNull { it.tag == "label" }
            ?.allText()?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { return cleanLabel(it) }
        val parent = el.parent
        if (parent != null) {
            val idx = parent.children.indexOf(el)
            for (j in idx - 1 downTo 0) {
                val sib = parent.children[j]
                if (sib.tag == "label" || sib.tag == "div" || sib.tag == "span" || sib.tag == "p") {
                    val t = cleanLabel(sib.allText().trim())
                    if (t.isNotEmpty() && t.length <= 60) return t
                }
            }
        }
        return humanize(el.attr("name")?.substringAfterLast('[')?.trimEnd(']') ?: id)
    }

    fun radioLabel(el: org.eu.blake7.dayline.core.provider.XmlElement): String {
        val id = el.attr("id") ?: ""
        labelsByFor[id]?.let { return it }
        return when {
            id.contains("send_all") -> "Send All"
            id.contains("send_required") -> "Send Required Only"
            id.contains("dont_send") -> "Don't Send"
            else -> labelFor(el)
        }
    }

    fun groupLabel(name: String): String = when {
        name.endsWith("[Share_Details]") -> "Details"
        name.endsWith("[Share_Photo]") -> "Photo"
        name.endsWith("[Share_Other]") -> "Other"
        else -> humanize(name.substringAfterLast('[').trimEnd(']').ifEmpty { name })
    }

    val sections = mutableListOf<FormSection>()
    var heading = ""
    val fields = mutableListOf<FormField>()
    var submitLabel = "Submit"

    fun flushSection() {
        if (fields.isNotEmpty() || heading.isNotEmpty()) {
            sections.add(FormSection(heading, fields.toList()))
            fields.clear()
        }
        heading = ""
    }

    fun walk(el: org.eu.blake7.dayline.core.provider.XmlElement) {
        when (el.tag) {
            "script", "style", "label" -> return
            "h1", "h2", "h3", "h4", "h5" -> {
                val t = el.allText().trim()
                if (t.isNotEmpty()) {
                    flushSection()
                    heading = t
                }
                return
            }
            "button" -> {
                if ((el.attr("type") ?: "submit") == "submit") {
                    el.allText().trim().takeIf { it.isNotEmpty() }?.let { submitLabel = it }
                }
                return
            }
            "input" -> {
                val name = el.attr("name") ?: return
                when (el.attr("type")?.lowercase() ?: "text") {
                    "hidden" -> fields.add(FormField.Hidden(name, el.attr("value") ?: ""))
                    "password" -> fields.add(FormField.Password(name, labelFor(el)))
                    "radio" -> {
                        val value = el.attr("value") ?: "on"
                        val existing = fields.filterIsInstance<FormField.RadioGroup>()
                            .firstOrNull { it.name == name }
                        val option = value to radioLabel(el)
                        val checked = el.attr("checked") != null
                        if (existing == null) {
                            fields.add(
                                FormField.RadioGroup(
                                    name = name,
                                    label = groupLabel(name),
                                    options = listOf(option),
                                    selected = value.takeIf { checked },
                                ),
                            )
                        } else {
                            val i = fields.indexOf(existing)
                            fields[i] = existing.copy(
                                options = existing.options + option,
                                selected = value.takeIf { checked } ?: existing.selected,
                            )
                        }
                    }
                    "checkbox" -> fields.add(
                        FormField.Checkbox(
                            name = name,
                            label = labelFor(el),
                            value = el.attr("value") ?: "on",
                            checked = el.attr("checked") != null,
                        ),
                    )
                    "submit" -> el.attr("value")?.takeIf { it.isNotBlank() }?.let { submitLabel = it }
                    "button", "reset", "file", "image" -> Unit
                    else -> fields.add(
                        FormField.Text(name, labelFor(el), el.attr("value") ?: ""),
                    )
                }
                return
            }
            "textarea" -> {
                val name = el.attr("name") ?: return
                fields.add(FormField.Textarea(name, labelFor(el), el.allText().trim()))
                return
            }
            "select" -> {
                val name = el.attr("name") ?: return
                val options = el.all(tag = "option").map { opt ->
                    (opt.attr("value") ?: opt.allText().trim()) to opt.allText().trim()
                }
                val selected = el.all(tag = "option")
                    .firstOrNull { it.attr("selected") != null }
                    ?.let { it.attr("value") ?: it.allText().trim() }
                    ?: options.firstOrNull()?.first
                    ?: ""
                fields.add(FormField.Select(name, labelFor(el), options, selected))
                return
            }
        }
        el.children.forEach { walk(it) }
    }
    walk(form)
    flushSection()

    val csrfName = form.all(tag = "input")
        .firstOrNull { (it.attr("name") ?: "").startsWith("sk") && it.attr("type") == "hidden" }
        ?.attr("name") ?: ""

    return PortalForm(
        action = form.attr("action") ?: "",
        enctype = form.attr("enctype"),
        csrfName = csrfName,
        submitLabel = submitLabel,
        sections = sections,
    )
}

/**
 * Portal tables come in two shapes: data tables with a header row of th cells
 * (financial charges), and detail tables whose section title is a full-th row and
 * whose data rows carry the label in th and the value in td (medical, caregiver).
 * Both reduce to a header line (when present) and cell rows in document order.
 */
/**
 * Cell text with block children (address lines in divs) separated by spaces,
 * instead of mashed together by flat concatenation.
 */
private fun cellText(el: org.eu.blake7.dayline.core.provider.XmlElement): String {
    val blocks = el.children.filter { it.tag == "div" || it.tag == "p" || it.tag == "br" }
    return if (blocks.size > 1) {
        (listOf(el.text) + el.children.map { it.allText() }).joinToString(" ") { it.trim() }
            .replace(Regex("\\s+"), " ").trim()
    } else {
        el.allText().trim()
    }
}

private fun collectTable(table: org.eu.blake7.dayline.core.provider.XmlElement, out: MutableList<PortalBlock>) {
    val rows = table.all(tag = "tr").mapNotNull { r ->
        val cells = r.children.filter { it.tag == "th" || it.tag == "td" }
        if (cells.isEmpty()) null else cells
    }
    if (rows.isEmpty()) return

    fun cellsText(cells: List<org.eu.blake7.dayline.core.provider.XmlElement>) =
        cells.joinToString(" ") { it.allText().trim() }.trim()

    var headers: List<String> = emptyList()
    var pending = mutableListOf<List<PortalCell>>()
    fun flush() {
        if (pending.isNotEmpty()) {
            out.add(PortalBlock.Table(headers, pending.toList()))
            pending = mutableListOf()
            headers = emptyList()
        }
    }

    rows.forEachIndexed { index, cells ->
        val allTh = cells.all { it.tag == "th" }
        val dataFollows = rows.drop(index + 1).any { r -> r.any { it.tag == "td" } }
        when {
            // A multi-cell all-th row before data is the column header row.
            allTh && cells.size > 1 && dataFollows -> {
                flush()
                headers = cells.map { it.allText().trim() }
            }
            // A lone all-th row is a section title (medical, caregiver tables).
            allTh -> {
                flush()
                val text = cellsText(cells)
                if (text.isNotEmpty()) out.add(PortalBlock.Heading(text))
            }
            else -> pending.add(cells.map { c ->
                PortalCell(cellText(c), c.first(tag = "a")?.attr("href"))
            })
        }
    }
    flush()
}

/**
 * The absence-reporting form: CSRF field name/value (the name itself is
 * session-bound), the day radios, and the type options with their per-type
 * instruction text, matched through each option's data-target.
 */
internal fun parseAbsenceForm(html: String): AbsenceForm? {
    val root = Xml.parse(html)
    val form = root.all(tag = "form").firstOrNull { f ->
        f.all(tag = "input").any { (it.attr("name") ?: "").startsWith("sk") && it.attr("type") == "hidden" } &&
            f.all(tag = "input").any { it.attr("name") == "absence_day" }
    } ?: return null
    val labels = root.all(tag = "label").associate { (it.attr("for") ?: "") to it.allText().trim() }
    val csrf = form.all(tag = "input").first { (it.attr("name") ?: "").startsWith("sk") }
        ?: return null
    val days = form.all(tag = "input").filter { it.attr("name") == "absence_day" }
        .mapNotNull { r ->
            val value = r.attr("value") ?: return@mapNotNull null
            value to (labels[r.attr("id")] ?: value)
        }
    val defaultDay = form.all(tag = "input")
        .firstOrNull { it.attr("name") == "absence_day" && it.attr("checked") != null }
        ?.attr("value")
    val helpers = form.allWithClass("absence-type-response").mapNotNull { resp ->
        val key = "." + (resp.attr("class")?.split(Regex("\\s+"))
            ?.firstOrNull { it.startsWith("absence-type-response-") } ?: return@mapNotNull null)
        key to (resp.first(tag = "div")?.allText()?.trim() ?: "")
    }.toMap()
    val types = form.first(tag = "select")?.all(tag = "option")
        ?.mapNotNull { opt ->
            val value = opt.attr("value") ?: return@mapNotNull null
            if (value.isEmpty()) return@mapNotNull null
            AbsenceTypeOption(value, opt.allText().trim(), helpers[opt.attr("data-target")] ?: "")
        }
        ?: emptyList()
    if (days.isEmpty() || types.isEmpty()) return null
    return AbsenceForm(
        action = form.attr("action") ?: "",
        csrfName = csrf.attr("name") ?: "",
        csrfValue = csrf.attr("value") ?: "",
        days = days,
        defaultDay = defaultDay,
        types = types,
    )
}

internal fun formatMinutes(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    val pad2: (Int) -> String = { if (it < 10) "0$it" else it.toString() }
    return "${pad2(h)}:${pad2(m)}"
}

/**
 * `/calendar/month/{y}/{m}`: a month grid of `<td>` cells, each holding a
 * `calendar-date` day number and a `calendar-events` list of badge links titled with
 * the event name. Other-month cells are skipped; prev/next month links drive nav.
 * Structure verified against a live caregiver session, December 2026.
 */
internal fun parseCalendarMonth(html: String, year: Int, month: Int): CalendarMonth {
    val root = Xml.parse(html)
    val events = mutableListOf<CalendarEvent>()
    for (cell in root.all(tag = "td")) {
        if (cell.hasClass("other-month")) continue
        val day = cell.firstWithClass("calendar-date")?.allText()?.trim()?.toIntOrNull() ?: continue
        val date = runCatching { LocalDate(year, month, day) }.getOrNull() ?: continue
        for (link in cell.firstWithClass("calendar-events")?.all(tag = "a").orEmpty()) {
            val title = (link.attr("title") ?: link.allText()).trim()
            if (title.isEmpty()) continue
            events.add(
                CalendarEvent(
                    id = (link.attr("href") ?: "").substringAfter('#')
                        .ifEmpty { "$date $title" },
                    date = date,
                    title = title,
                    kind = when (link.attr("data-calendar-item-type")?.lowercase()) {
                        "assessment" -> EventKind.Assessment
                        "holiday" -> EventKind.Holiday
                        "event" -> EventKind.Event
                        else -> EventKind.Other
                    },
                ),
            )
        }
    }
    // Encode months zero-based: year*12 + (month-1). With year*12+month a
    // December link decoded to month 0 of the following year, crashing `Month()`.
    val navKeys = root.all(tag = "a").mapNotNull {
        Regex("calendar/month/(\\d{4})/(\\d{1,2})").find(it.attr("href") ?: "")
            ?.groupValues?.let { g ->
                val m = g[2].toInt()
                if (m in 1..12) g[1].toInt() * 12 + (m - 1) else null
            }
    }.toSet().sorted()
    val current = year * 12 + (month - 1)
    fun ref(key: Int) = MonthRef(key / 12, key % 12 + 1)
    return CalendarMonth(
        year = year,
        month = month,
        prevMonth = navKeys.lastOrNull { it < current }?.let(::ref),
        nextMonth = navKeys.firstOrNull { it > current }?.let(::ref),
        events = events.sortedWith(compareBy({ it.date }, { it.title })),
    )
}
