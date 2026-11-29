package com.znova.original.life

import com.znova.engine.life.ChangeAttitudeOf
import com.znova.engine.life.HasPursuit
import com.znova.engine.life.LeaveRule
import com.znova.engine.life.LifeActivityDef
import com.znova.engine.life.LifeContentBuilder
import com.znova.engine.life.LifeEventDef
import com.znova.engine.life.LifeModule
import com.znova.engine.life.LossRule
import com.znova.engine.life.MeetNpc
import com.znova.engine.life.NpcAct
import com.znova.engine.life.NpcPresent
import com.znova.engine.life.NpcReactionDef
import com.znova.engine.life.OpenOpportunity
import com.znova.engine.life.OpenSpec
import com.znova.engine.life.OpportunityGen
import com.znova.engine.life.OpportunityOpen
import com.znova.engine.life.Rarity
import com.znova.engine.rules.AddMoney
import com.znova.engine.rules.AgeBetween
import com.znova.engine.rules.Chance
import com.znova.engine.rules.ChangeStat
import com.znova.engine.rules.ClearFlag
import com.znova.engine.rules.Condition
import com.znova.engine.rules.Effect
import com.znova.engine.rules.HasFlag
import com.znova.engine.rules.HasNpc
import com.znova.engine.rules.HasTag
import com.znova.engine.rules.RaiseTag
import com.znova.engine.rules.Schedule
import com.znova.engine.rules.SetFlag
import com.znova.engine.rules.ShiftView
import com.znova.engine.rules.SkillAtLeast
import com.znova.engine.rules.SkillCheck
import com.znova.engine.rules.When
import com.znova.engine.rules.not
import com.znova.engine.content.WeightRule
import com.znova.engine.core.ActivityId
import com.znova.engine.life.Note
import com.znova.engine.rules.MoneyBetween
import com.znova.engine.rules.Sequence
import com.znova.engine.state.Tier
import com.znova.original.Act
import com.znova.original.Evt
import com.znova.engine.rules.Sequence as EffectSequence
import com.znova.original.Flag
import com.znova.original.Role
import com.znova.original.Skills
import com.znova.original.Slot
import com.znova.original.Stats
import com.znova.original.Tag
import com.znova.original.Views
import com.znova.original.activity
import com.znova.original.ch
import com.znova.original.grow
import com.znova.original.oneOf
import com.znova.original.req

// Chain: JOB_HUNT -> (JOB_FACTORY | JOB_SHOP) -> meet colleague -> COLLEAGUE_TIP -> JOB_CLERK (Replace the old job)
//        job month -> BOSS_NOTICES -> (raise | head down)
//        JOB_FACTORY -> STRIKE_TALK -> (join | stay quiet | inform) -> maybe fired -> JOB_HUNT
//        LAYOFF (random, rebels more) -> unemployed -> JOB_HUNT
object WorkModule : LifeModule {
    override fun register(builder: LifeContentBuilder) {
        jobs(builder)
        events(builder)
        people(builder)
        sources(builder)
    }

    private fun job(
        id: ActivityId,
        label: String,
        pay: Long,
        extra: List<Effect> = emptyList(),
        conditions: List<Condition> = emptyList(),
        unemployedOnly: Boolean = true,
    ): LifeActivityDef =
        activity(
            id, label, "work", null,
            conditions = listOf(
                AgeBetween(16, 60),
                HasFlag(Flag.REGISTERED),
            ) +
                (if (unemployedOnly) listOf(!HasFlag(Flag.EMPLOYED)) else emptyList()) +
                conditions,
            onStart = listOf(
                SetFlag(Flag.EMPLOYED),
                ClearFlag(Flag.FIRED),
                When(!HasNpc(Role.COLLEAGUE), MeetNpc(Role.COLLEAGUE, Slot.COLLEAGUE, 1)),
            ),
            onMonth = listOf(
                AddMoney(pay),
                Chance(0.04, Schedule(Evt.BOSS_NOTICES, 1)),
            ) + extra,
            continueWhen = listOf(
                HasFlag(Flag.EMPLOYED),
                AgeBetween(0, 65),
                HasFlag(Flag.REGISTERED),
            ),
            leave = LeaveRule(
                effects = listOf(ClearFlag(Flag.EMPLOYED)),
                restartCooldownMonths = 3,
            ),
            intentViews = mapOf(Views.AMBITION to 0.2),
        )

    private fun jobs(b: LifeContentBuilder) {
        // Job search: unpredictable leads, including scams and dead ends.
        b.activity(
            activity(
                Act.JOB_HUNT, "Look for work", "work", 2,
                initiative = true,
                slotCost = 0,
                conditions = listOf(
                    AgeBetween(16, 65),
                    !HasFlag(Flag.EMPLOYED),
                ),
                check = SkillCheck(Skills.RAPPORT, 6),
                onMonth = listOf(grow(Skills.RAPPORT, 0.05)),
                onSuccess = listOf(
                    oneOf(
                        0.40 to OpenOpportunity(
                            OpenSpec(
                                Act.JOB_FACTORY,
                                Rarity.UNCOMMON,
                                6,
                                "job_hunt",
                                text = "A foreman has a place for you.",
                            ),
                        ),
                        0.25 to OpenOpportunity(
                            OpenSpec(
                                Act.JOB_SHOP,
                                Rarity.UNCOMMON,
                                6,
                                "job_hunt",
                                text = "A shop needs a clerk.",
                            ),
                        ),
                        0.15 to Sequence(
                            listOf(
                                OpenOpportunity(
                                    OpenSpec(
                                        Act.JOB_FACTORY,
                                        Rarity.UNCOMMON,
                                        6,
                                        "job_hunt",
                                        text = "The foreman has a place.",
                                    ),
                                ),
                                OpenOpportunity(
                                    OpenSpec(
                                        Act.JOB_SHOP,
                                        Rarity.UNCOMMON,
                                        6,
                                        "job_hunt",
                                        text = "The shop also has a place. Two doors.",
                                    ),
                                ),
                            ),
                        ),
                        0.20 to Sequence(
                            listOf(
                                Note(
                                    Tier.MEDIUM,
                                    "A man at the labour exchange talks to you for forty minutes about his own life. It is a good life. It is not a job.",
                                ),
                                ChangeStat(Stats.SPIRIT, 1),
                            ),
                        ),
                    ),
                ),
                onFailure = listOf(
                    oneOf(
                        0.5 to ChangeStat(Stats.SPIRIT, -2),
                        0.3 to Schedule(Evt.SCAM_RECRUITER, 1),
                        0.2 to Note(
                            Tier.MINOR,
                            "Nobody called back. One person called back to say nobody would.",
                        ),
                    ),
                ),
            ),
        )

        // Informal work: no registration, no contract, no guarantees.
        b.activity(
            activity(
                Act.JOB_ODD, "Day labour", "work", 2,
                initiative = true,
                conditions = listOf(
                    AgeBetween(16, 65),
                    !HasFlag(Flag.EMPLOYED),
                ),
                onMonth = listOf(
                    oneOf(
                        0.70 to AddMoney(70),
                        0.20 to Sequence(
                            listOf(
                                AddMoney(30),
                                Note(
                                    Tier.MINOR,
                                    "You were paid mostly in vodka and some in respect.",
                                ),
                            ),
                        ),
                        0.10 to Note(
                            Tier.MEDIUM,
                            "The man you worked for has left town. So has your pay.",
                        ),
                    ),
                    Chance(0.15, ChangeStat(Stats.BODY, -1)),
                ),
                text = "Cash in hand, nothing on paper. You do not officially exist but you are officially tired.",
            ),
        )

        // Formal employment.
        b.activity(
            job(
                Act.JOB_FACTORY,
                "Factory job",
                140,
                extra = listOf(
                    Chance(0.04, ChangeStat(Stats.BODY, -1)),
                ),
            ),
        )

        b.activity(
            job(
                Act.JOB_SHOP,
                "Shop clerk",
                110,
                extra = listOf(
                    grow(Skills.RAPPORT, 0.05),
                ),
            ),
        )

        b.activity(
            job(
                Act.JOB_CLERK,
                "Office clerk",
                190,
                extra = listOf(
                    grow(Skills.INTELLECT, 0.05),
                ),
                conditions = listOf(
                    SkillAtLeast(Skills.INTELLECT, 3),
                    !HasPursuit(Act.JOB_FACTORY),
                    !HasPursuit(Act.JOB_SHOP),
                ),
                unemployedOnly = false,
            ).copy(
                participants = listOf(
                    req(Slot.COLLEAGUE, Role.COLLEAGUE),
                ),
            ),
        )
    }

    private fun events(b: LifeContentBuilder) {
        // Boss notices
        b.event(
            LifeEventDef(
                Evt.BOSS_NOTICES,
                Tier.MEDIUM,
                "Your boss has noticed you. This is rarely good news and sometimes is.",
                conditions = listOf(HasFlag(Flag.EMPLOYED)),
                stillValid = listOf(HasFlag(Flag.EMPLOYED)),
                weight = 0.0,
                choices = listOf(
                    ch(
                        "ask",
                        "Ask for a raise",
                        check = SkillCheck(Skills.RAPPORT, 8),
                        ok = listOf(
                            AddMoney(150),
                            ShiftView(Views.AMBITION, 1),
                        ),
                        fail = listOf(
                            ChangeStat(Stats.SPIRIT, -3),
                        ),
                        text = "A raise. The boss calls it 'investing in people'.",
                        failText = "The boss laughs. Not unkindly, which is worse.",
                    ),
                    ch(
                        "quiet",
                        "Keep your head down",
                        ok = listOf(ShiftView(Views.ORDER, 1)),
                        text = "You keep working.",
                    ),
                ),
            ),
        )

        // Recruitment scam: scheduled after a failed job search.
        b.event(
            LifeEventDef(
                Evt.SCAM_RECRUITER,
                Tier.MEDIUM,
                "A recruiter with excellent shoes tells {name} there is a job. It only needs a small 'training fee'.",
                weight = 0.0,
                choices = listOf(
                    ch(
                        "pay",
                        "Pay the fee",
                        enabled = listOf(MoneyBetween(min = 80)),
                        locked = "Needs 80",
                        ok = listOf(AddMoney(-80)),
                        text = "He writes you a receipt on a napkin. The napkin is the job.",
                    ),
                    ch(
                        "check",
                        "Ask for the company's address",
                        check = SkillCheck(Skills.AWARENESS, 6),
                        ok = listOf(
                            grow(Skills.AWARENESS, 0.5),
                        ),
                        fail = listOf(
                            AddMoney(-80),
                            ChangeStat(Stats.SPIRIT, -2),
                        ),
                        text = "He remembers an urgent appointment elsewhere. You remember his shoes.",
                        failText = "You were too polite to ask. He was not too polite to take it.",
                    ),
                ),
            ),
        )

        b.event(
            LifeEventDef(
                Evt.COMPANY_TROUBLE, Tier.MEDIUM,
                "Rumours at work: orders are down, the director's car is for sale, and a man from the ministry walks the floor with a clipboard.",
                conditions = listOf(HasFlag(Flag.EMPLOYED), !HasFlag(Flag.COMPANY_TROUBLE)),
                weight = 0.2, cooldownMonths = 24, group = "work",
                weightRules = listOf(WeightRule(HasTag(Tag.REBEL), 1.5)),
                onTrigger = listOf(SetFlag(Flag.COMPANY_TROUBLE), Schedule(Evt.LAYOFF, 4)),
                choices = listOf(
                    ch(
                        "boss", "Go and talk to the boss",
                        check = SkillCheck(Skills.RAPPORT, 8),
                        ok = listOf(SetFlag(Flag.PROTECTED)),
                        fail = listOf(ChangeStat(Stats.SPIRIT, -2)),
                        text = "'Your name is not on the list,' he says. He says it twice, like a man who has seen the list.",
                        failText = "He pats your shoulder in the way people do before things happen.",
                    ),
                    ch(
                        "cv", "Quietly start looking",
                        ok = listOf(
                            OpenOpportunity(
                                OpenSpec(
                                    Act.JOB_SHOP,
                                    Rarity.UNCOMMON,
                                    5,
                                    "rumour",
                                    text = "A shop remembers you."
                                )
                            )
                        ),
                        text = "You update the one document you own.",
                    ),
                    ch("quiet", "Keep your head down", text = "You work extremely carefully. Everyone does."),
                ),
            ),
        )
        b.event(
            LifeEventDef(
                Evt.LAYOFF, Tier.MEDIUM, "",
                weight = 0.0,
                stillValid = listOf(HasFlag(Flag.EMPLOYED)),
                onTrigger = listOf(
                    When(
                        HasFlag(Flag.PROTECTED),
                        Sequence(
                            ClearFlag(Flag.PROTECTED), ClearFlag(Flag.COMPANY_TROUBLE),
                            Note(
                                Tier.MEDIUM,
                                "The cuts come. Forty names. Not yours. You have never felt so guilty for no reason."
                            )
                        ),
                        oneOf(
                            0.55 to Sequence(
                                ClearFlag(Flag.EMPLOYED), SetFlag(Flag.FIRED), ClearFlag(Flag.COMPANY_TROUBLE),
                                Note(
                                    Tier.MEDIUM,
                                    "{name} is let go. The letter says 'restructuring'. The corridor says 'the director's nephew'."
                                ),
                            ),
                            0.30 to Sequence(
                                ClearFlag(Flag.COMPANY_TROUBLE),
                                Note(
                                    Tier.MEDIUM,
                                    "The ministry man loses interest. The factory survives out of administrative laziness."
                                ),
                            ),
                            0.15 to Sequence(
                                ClearFlag(Flag.COMPANY_TROUBLE), AddMoney(120),
                                Note(
                                    Tier.MEDIUM,
                                    "A new owner arrives with a briefcase and a bonus. Nobody asks where it came from."
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )

        b.event(
            LifeEventDef(
                Evt.STRIKE_TALK,
                Tier.MEDIUM,
                "Men by the loading dock are whispering about a strike. One of them looks at {name}.",
                conditions = listOf(HasPursuit(Act.JOB_FACTORY)),
                weight = 0.3,
                cooldownMonths = 12,
                choices = listOf(
                    ch(
                        "join",
                        "Join them",
                        check = SkillCheck(Skills.RAPPORT, 8),
                        ok = listOf(
                            ShiftView(Views.ORDER, -1),
                            RaiseTag(Tag.REBEL),
                            AddMoney(100),
                        ),
                        fail = listOf(
                            ClearFlag(Flag.EMPLOYED),
                            SetFlag(Flag.FIRED),
                            RaiseTag(Tag.REBEL),
                        ),
                        text = "They win a bonus. The foreman will remember your face.",
                        failText = "The list of names was read out loud. Yours was on it.",
                    ),
                    ch(
                        "quiet",
                        "Stay out of it",
                        ok = listOf(ShiftView(Views.ORDER, 1)),
                        text = "You eat your lunch very carefully.",
                    ),
                    ch(
                        "inform",
                        "Tell the foreman",
                        ok = listOf(
                            ShiftView(Views.ORDER, 2),
                            ShiftView(Views.KINSHIP, -1),
                            AddMoney(50),
                            SetFlag(Flag.INFORMER),
                            Schedule(Evt.GRUDGE, 6),
                        ),
                        text = "The foreman is very pleased. The men are not.",
                    ),
                ),
            ),
        )

        b.event(
            LifeEventDef(
                Evt.GRUDGE, Tier.MEDIUM,
                "Somebody from the loading dock has written something about {name} on a wall. It is spelled correctly, which is how you know it's personal.",
                weight = 0.0, maxPerLife = 3,
                choices = listOf(
                    ch(
                        "confront", "Find them",
                        check = SkillCheck(Skills.PHYSICALITY, 8),
                        ok = listOf(ShiftView(Views.HARDNESS, 1)),
                        fail = listOf(ChangeStat(Stats.BODY, -8), ShiftView(Views.HARDNESS, 1)),
                        text = "He says nothing the whole time. That is the point of the knuckles.",
                        failText = "You were outnumbered, which is an academic term for 'on the floor'.",
                    ),
                    ch("paint", "Paint over it", ok = listOf(ShiftView(Views.KINSHIP, -1)), text = "The wall is cleaner than before. You are not."),
                ),
            ),
        )

        // Colleague offers a connection to an office job.
        b.event(
            LifeEventDef(
                Evt.COLLEAGUE_TIP,
                Tier.MEDIUM,
                "{npc.colleague} leans over: the office downtown needs a clerk, and nobody there can spell.",
                roles = listOf(
                    req(Slot.COLLEAGUE, Role.COLLEAGUE, required = true),
                ),
                stillValid = listOf(NpcPresent(Slot.COLLEAGUE)),
                conditions = listOf(
                    SkillAtLeast(Skills.INTELLECT, 3),
                ),
                weight = 0.0,
                maxPerLife = 2,
                choices = listOf(
                    ch(
                        "thanks",
                        "Take the tip",
                        ok = listOf(
                            ChangeAttitudeOf(Slot.COLLEAGUE, 1),
                            OpenOpportunity(
                                OpenSpec(
                                    Act.JOB_CLERK,
                                    Rarity.UNCOMMON,
                                    4,
                                    "colleague",
                                    Slot.COLLEAGUE,
                                    LossRule.CONTINUE,
                                    "{npc.colleague} put in a word for you.",
                                ),
                            ),
                        ),
                        text = "You say thanks. You mean it, mostly.",
                    ),
                    ch(
                        "ignore",
                        "Not interested",
                        text = "You nod and keep your options to yourself.",
                    ),
                ),
            ),
        )
    }

    private fun people(b: LifeContentBuilder) {
        b.reaction(
            NpcReactionDef(
                id = "colleague_tips_job",
                who = req(Slot.COLLEAGUE, Role.COLLEAGUE, minAttitude = 0),
                act = NpcAct.Raise(Evt.COLLEAGUE_TIP),
                conditions = listOf(
                    SkillAtLeast(Skills.INTELLECT, 3),
                    !OpportunityOpen(Act.JOB_CLERK),
                    !HasPursuit(Act.JOB_CLERK),
                ),
                chance = 0.1,
                cooldownMonths = 12,
            ),
        )
    }

    private fun sources(b: LifeContentBuilder) {
        b.opportunity(
            OpportunityGen(
                "gen_factory",
                OpenSpec(Act.JOB_FACTORY, Rarity.COMMON, 4, "gen", text = "A factory is hiring."),
                conditions = listOf(AgeBetween(16, 60), !HasFlag(Flag.EMPLOYED)),
                cooldownMonths = 4,
            ),
        )
        b.opportunity(
            OpportunityGen(
                "gen_shop",
                OpenSpec(Act.JOB_SHOP, Rarity.COMMON, 4, "gen", text = "A shop has a vacancy."),
                conditions = listOf(AgeBetween(16, 60), !HasFlag(Flag.EMPLOYED)),
                cooldownMonths = 4,
            ),
        )
    }
}
