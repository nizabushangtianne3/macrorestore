package dev.niza.macrorestore.common

/** 本应用 TTS 是否正在播报（约束「正在播报」用）；由 speak 动作与报时的 UtteranceProgressListener 维护。 */
object SpeechState {
    @Volatile
    var speaking: Boolean = false

    /** MacroDroid 式「抽屉」（快速宏面板）当前是否打开。 */
    @Volatile
    var drawerOpen: Boolean = false
}
