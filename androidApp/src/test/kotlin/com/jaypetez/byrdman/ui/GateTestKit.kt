package com.jaypetez.byrdman.ui

/** (A copy of :engine's test helper, for LicencesTest here.) Types an answer to the grown-up check on screen (the right one, or [right] false: a wrong one), then OK. */
internal fun Menu.answerGate(right: Boolean = true) {
    val gate = screen as Screen.ParentGate
    val n = if (right) gate.question.answer else gate.question.answer + 1
    for (ch in n.toString()) press(ParentGate.id(ch.toString()))
    press(ParentGate.id(ParentGate.OK))
}
