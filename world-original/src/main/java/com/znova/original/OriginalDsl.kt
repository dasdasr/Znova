package com.znova.original

import com.znova.engine.content.ActivityDef
import com.znova.engine.content.ChoiceDef
import com.znova.engine.rules.Sequence as EffectSequence
import com.znova.engine.core.ActivityId
import com.znova.engine.core.ChoiceId
import com.znova.engine.core.FlagKey
import com.znova.engine.core.RoleKey
import com.znova.engine.core.SkillKey
import com.znova.engine.core.UnlockId
import com.znova.engine.core.ViewKey
import com.znova.engine.life.LeaveRule
import com.znova.engine.life.LifeActivityDef
import com.znova.engine.life.LossRule
import com.znova.engine.life.OpenSpec
import com.znova.engine.life.ParticipantReq
import com.znova.engine.life.UnpaidPolicy
import com.znova.engine.rules.Chance
import com.znova.engine.rules.ChangeSkill
import com.znova.engine.rules.ClearFlag
import com.znova.engine.rules.Condition
import com.znova.engine.rules.Effect
import com.znova.engine.rules.SetFlag
import com.znova.engine.rules.SkillAtLeast
import com.znova.engine.rules.SkillCheck
import com.znova.engine.rules.When
import com.znova.engine.rules.not
import com.znova.engine.state.Tier

/** Basic training stops here: a year of play must not reach the maximum. */
internal const val SOFT_CAP = 7

internal fun grow(skill: SkillKey, p: Double): Effect =
    When(!SkillAtLeast(skill, SOFT_CAP), Chance(p, ChangeSkill(skill, 1)))

internal fun gain(skill: SkillKey): Effect = When(!SkillAtLeast(skill, SOFT_CAP), ChangeSkill(skill, 1))

internal fun req(
    slot: RoleKey,
    npcRole: RoleKey? = null,
    required: Boolean = false,
    minAttitude: Int = -10,
) = ParticipantReq(slot, npcRole, required, minAttitude)

internal fun ch(
    id: String,
    label: String,
    ok: List<Effect> = emptyList(),
    fail: List<Effect> = emptyList(),
    check: SkillCheck? = null,
    enabled: List<Condition> = emptyList(),
    visible: List<Condition> = emptyList(),
    locked: String? = null,
    text: String = "",
    failText: String? = null,
) = ChoiceDef(ChoiceId(id), label, visible, enabled, locked, check, ok, fail, text, failText)

@Suppress("LongParameterList")
internal fun activity(
    id: ActivityId,
    label: String,
    category: String,
    duration: Int?,
    initiative: Boolean = false,
    conditions: List<Condition> = emptyList(),
    monthlyCost: Long = 0,
    unpaid: UnpaidPolicy = UnpaidPolicy.PAUSE,
    check: SkillCheck? = null,
    onStart: List<Effect> = emptyList(),
    onMonth: List<Effect> = emptyList(),
    onSuccess: List<Effect> = emptyList(),
    onFailure: List<Effect> = emptyList(),
    continueWhen: List<Condition> = emptyList(),
    who: List<ParticipantReq> = emptyList(),
    opens: List<OpenSpec> = emptyList(),
    leave: LeaveRule = LeaveRule(keepPercent = 30, restartCooldownMonths = 3),
    tier: Tier = Tier.MINOR,
    text: String = "",
    failText: String? = null,
    unlock: UnlockId? = null,
    lost: LossRule = LossRule.CONTINUE,
    repeatable: Boolean = true,
    intentViews: Map<ViewKey, Double> = emptyMap(),
    slotCost: Int = 1,
    moneyCost: Long = 0,
) = LifeActivityDef(
    base = ActivityDef(id, label, category, conditions, 1, 0, check, onSuccess, onFailure, text, failText, tier, unlock),
    durationMonths = duration,
    initiative = initiative,
    continueWhen = continueWhen,
    repeatable = repeatable,
    monthlyCost = monthlyCost,
    onUnpaid = unpaid,
    onStart = onStart,
    onMonth = onMonth,
    leave = leave,
    participants = who,
    onParticipantLost = lost,
    opens = opens,
    intentViews = intentViews,
)

/** Weighted outcome table. Weights should sum to ~1.0; the rest does nothing. */
internal fun oneOf(vararg branches: Pair<Double, Effect>): Effect {
    val list = branches.toList()
    fun build(i: Int, remaining: Double): Effect? {
        if (i >= list.size) return null
        val (w, e) = list[i]
        val p = if (remaining <= 0.0) 1.0 else (w / remaining).coerceIn(0.0, 1.0)
        return Chance(p, e, build(i + 1, remaining - w))
    }
    return build(i = 0, remaining = 1.0) ?: EffectSequence(emptyList())
}

internal val HOMES = listOf(Flag.HOME_PARENTS, Flag.HOME_RENT, Flag.HOME_DORM, Flag.HOME_FRIEND, Flag.HOMELESS)

/** One home at a time. Registration (propiska) goes with the home, or is lost. */
internal fun moveInto(home: FlagKey, registered: Boolean): Effect =
    EffectSequence(
        buildList<Effect> {
            HOMES.forEach { add(ClearFlag(it)) }
            add(SetFlag(home))
            add(if (registered) SetFlag(Flag.REGISTERED) else ClearFlag(Flag.REGISTERED))
        },
    )
