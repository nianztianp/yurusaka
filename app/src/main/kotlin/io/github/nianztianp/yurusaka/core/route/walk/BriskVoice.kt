package io.github.nianztianp.yurusaka.core.route.walk

/**
 * A spoken 快走 cue (`docs/BRISK_WALK.md`, "Voice cues"). The text itself is Japanese and lives in `res/values/strings.xml`
 * (`brisk_voice_*`); this is only which one to say, with its number.
 */
enum class BriskVoiceKind {
    /** インターバル: the walk starts with a fast phase (「速く歩きましょう」). */
    FAST,

    /** インターバル: a fast phase after [BriskVoiceCue.sets] finished sets (「2セット完了。速く歩きましょう」). */
    FAST_AFTER_SETS,

    /** インターバル: a slow phase starts (「ゆっくり歩きましょう」). */
    SLOW,

    /** タイム挑戦: [BriskVoiceCue.seconds] behind the target (「30秒遅れています」). */
    BEHIND,

    /** タイム挑戦: back on (or ahead of) the target (「目標ペースに戻りました」). */
    CAUGHT_UP,
}

/** One cue to speak: [sets] for [BriskVoiceKind.FAST_AFTER_SETS], [seconds] for [BriskVoiceKind.BEHIND]; 0 otherwise. */
data class BriskVoiceCue(val kind: BriskVoiceKind, val sets: Int = 0, val seconds: Int = 0)

/**
 * Voice cues are spoken at exactly the moments of the vibration cues: one per [BriskBuzz] of a [BriskUpdate], in the same
 * order, with the numbers taken from the same snapshot. Pure (no Android), tested in `BriskVoiceTest`.
 */
object BriskVoice {
    fun cuesFor(update: BriskUpdate): List<BriskVoiceCue> = cuesFor(update.buzzes, update.ui)

    fun cuesFor(buzzes: List<BriskBuzz>, ui: BriskUi): List<BriskVoiceCue> = buzzes.map { cueFor(it, ui) }

    fun cueFor(buzz: BriskBuzz, ui: BriskUi): BriskVoiceCue = when (buzz) {
        // At the start of a fast phase `sets` is the number of fast phases already finished (the running one does not count).
        BriskBuzz.FAST -> if (ui.sets > 0) BriskVoiceCue(BriskVoiceKind.FAST_AFTER_SETS, sets = ui.sets) else BriskVoiceCue(BriskVoiceKind.FAST)
        BriskBuzz.SLOW -> BriskVoiceCue(BriskVoiceKind.SLOW)
        BriskBuzz.BEHIND -> BriskVoiceCue(BriskVoiceKind.BEHIND, seconds = BehindAlarm.BEHIND_SEC)
        BriskBuzz.CAUGHT_UP -> BriskVoiceCue(BriskVoiceKind.CAUGHT_UP)
    }
}
