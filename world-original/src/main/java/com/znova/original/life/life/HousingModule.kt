package com.znova.original.life

import com.znova.engine.life.ChangeAttitudeOf
import com.znova.engine.life.LifeContentBuilder
import com.znova.engine.life.LifeEventDef
import com.znova.engine.life.LifeModule
import com.znova.engine.life.LossRule
import com.znova.engine.life.MissedPolicy
import com.znova.engine.life.NpcAct
import com.znova.engine.life.NpcAttitudeBetween
import com.znova.engine.life.NpcPresent
import com.znova.engine.life.NpcReactionDef
import com.znova.engine.life.NpcRemembers
import com.znova.engine.life.OpenSpec
import com.znova.engine.life.OpportunityGen
import com.znova.engine.life.Rarity
import com.znova.engine.life.Remember
import com.znova.engine.rules.AddMoney
import com.znova.engine.rules.AgeBetween
import com.znova.engine.rules.ChangeStat
import com.znova.engine.rules.ClearFlag
import com.znova.engine.rules.FlagOlderThan
import com.znova.engine.rules.HasFlag
import com.znova.engine.rules.HasNpc
import com.znova.engine.rules.MoneyBetween
import com.znova.engine.rules.Schedule
import com.znova.engine.rules.Sequence
import com.znova.engine.rules.SetFlag
import com.znova.engine.rules.SkillCheck
import com.znova.engine.rules.When
import com.znova.engine.rules.not
import com.znova.engine.rules.or
import com.znova.engine.rules.ChangeAttitude
import com.znova.engine.state.Tier
import com.znova.original.Act
import com.znova.original.Evt
import com.znova.original.Flag
import com.znova.original.Role
import com.znova.original.Skills
import com.znova.original.Slot
import com.znova.original.Stats
import com.znova.original.activity
import com.znova.original.ch
import com.znova.original.moveInto
import com.znova.original.req

// Chain: rent -> debt -> RENT_ARREARS -> (plead | parents | street) -> HOMELESS
//        HOMELESS -> HOMELESS_NIGHT / STATE_DORM_OFFER / friend offers COUCH_SURF -> HOST_ASKS_LEAVE -> (stay | street)
//        low money -> bank offers BANK_LOAN -> LOAN_COLLECTOR -> (pay | stall | men with polite faces)
object HousingModule : LifeModule {
    private fun evict() = Sequence(moveInto(Flag.HOMELESS, false), ChangeStat(Stats.SPIRIT, -3))

    override fun register(builder: LifeContentBuilder) {
        upkeep(builder)
        actions(builder)
        events(builder)
        people(builder)
        loan(builder)
    }

    private fun upkeep(b: LifeContentBuilder) {
        b.upkeep(When(HasFlag(Flag.HOME_PARENTS), AddMoney(-5)))
        b.upkeep(When(HasFlag(Flag.HOME_RENT), AddMoney(-60)))
        b.upkeep(When(HasFlag(Flag.HOME_DORM), AddMoney(-10)))
        b.upkeep(When(HasFlag(Flag.HOME_FRIEND), AddMoney(-5)))
        b.upkeep(When(HasFlag(Flag.IN_DEBT), AddMoney(-10)))
        b.upkeep(
            When(
                HasFlag(Flag.HOMELESS),
                Sequence(ChangeStat(Stats.BODY, -1), ChangeStat(Stats.SPIRIT, -1)),
            ),
        )
    }

    private fun actions(b: LifeContentBuilder) {
        b.activity(
            activity(
                Act.MOVE_TO_PARENTS, "Go back to your parents", "home", 1,
                initiative = true, slotCost = 0,
                conditions = listOf(!HasFlag(Flag.HOME_PARENTS), HasNpc(Role.PARENT, minAttitude = -3)),
                check = SkillCheck(Skills.RAPPORT, 6),
                onSuccess = listOf(moveInto(Flag.HOME_PARENTS, true), ChangeStat(Stats.SPIRIT, -1)),
                onFailure = listOf(ChangeAttitude(Role.PARENT, -1)),
                text = "Your old room. Your old wallpaper. Your old argument, resumed mid-sentence.",
                failText = "'We will talk about it at dinner.' They did not mean this dinner.",
            ),
        )
        b.activity(
            activity(
                Act.RENT_ROOM, "Rent a room", "home", 1,
                initiative = true, slotCost = 0, moneyCost = 120,
                conditions = listOf(AgeBetween(18, 80), !HasFlag(Flag.HOME_RENT)),
                onSuccess = listOf(moveInto(Flag.HOME_RENT, true)),
                text = "The landlady calls it 'a room with character'. The character is damp.",
            ),
        )
        b.activity(
            activity(
                Act.COUCH_SURF, "Crash at {npc.host}'s", "home", 1,
                slotCost = 0,
                conditions = listOf(!HasFlag(Flag.HOME_FRIEND)),
                who = listOf(req(Slot.HOST, Role.FRIEND, required = true, minAttitude = 3)),
                onSuccess = listOf(
                    moveInto(Flag.HOME_FRIEND, false),
                    Schedule(Evt.HOST_ASKS_LEAVE, 5),
                ),
                lost = LossRule.END,
                text = "A sofa, a blanket that smells of someone else's life, and a door you must not slam.",
            ),
        )
    }

    private fun events(b: LifeContentBuilder) {
        b.event(
            LifeEventDef(
                Evt.RENT_ARREARS, Tier.MEDIUM,
                "The landlady knocks in a rhythm {name} recognises as the rhythm of arrears.",
                conditions = listOf(HasFlag(Flag.HOME_RENT), MoneyBetween(max = -120)),
                weight = 1.0,
                cooldownMonths = 12,
                group = "money",
                choices = listOf(
                    ch(
                        "plead", "Plead for another month",
                        check = SkillCheck(Skills.RAPPORT, 8),
                        ok = listOf(ChangeStat(Stats.SPIRIT, -1)),
                        fail = listOf(evict()),
                        text = "She gives you until the first. She will not give you a second 'until'.",
                        failText = "The room has already been promised to her nephew.",
                    ),
                    ch(
                        "parents", "Go back to your parents",
                        visible = listOf(HasNpc(Role.PARENT, minAttitude = -3)),
                        ok = listOf(moveInto(Flag.HOME_PARENTS, true), ChangeStat(Stats.SPIRIT, -2)),
                        text = "Mother opens the door before you knock. She has been waiting, which is worse.",
                    ),
                    ch("leave", "Pack and leave", ok = listOf(evict()), text = "You leave a note. She keeps the deposit and the kettle."),
                ),
            ),
        )
        b.event(
            LifeEventDef(
                Evt.HOMELESS_NIGHT, Tier.MEDIUM,
                "Night. {name} has a bag, a bench, and a rapidly developing relationship with the cold.",
                conditions = listOf(HasFlag(Flag.HOMELESS)),
                weight = 1.0, cooldownMonths = 6,
                choices = listOf(
                    ch(
                        "railway", "Wait out the night at the railway station",
                        check = SkillCheck(Skills.ADAPTABILITY, 7),
                        ok = listOf(ChangeStat(Stats.BODY, -2)),
                        fail = listOf(ChangeStat(Stats.BODY, -6), AddMoney(-30)),
                        text = "A conductor lets you sit if you do not look comfortable.",
                        failText = "Someone has been very interested in your bag.",
                    ),
                    ch(
                        "knock", "Knock on an old acquaintance's door",
                        check = SkillCheck(Skills.RAPPORT, 7),
                        ok = listOf(ChangeStat(Stats.SPIRIT, 1)),
                        fail = listOf(ChangeStat(Stats.SPIRIT, -3)),
                        text = "A floor, a cup of tea, and no questions until morning.",
                        failText = "He pretends to be out. You can hear him pretending.",
                    ),
                ),
            ),
        )
        b.event(
            LifeEventDef(
                Evt.STATE_DORM_OFFER, Tier.MEDIUM,
                "A clerk at the housing office finds {name} in the register. There is a dormitory. There is always a dormitory.",
                conditions = listOf(HasFlag(Flag.HOMELESS), FlagOlderThan(Flag.HOMELESS, 2)),
                weight = 1.5, cooldownMonths = 6,
                choices = listOf(
                    ch(
                        "accept", "Take the bed",
                        ok = listOf(moveInto(Flag.HOME_DORM, true)),
                        text = "Ten square metres, three roommates, one kettle, one stamp in your passport. You exist again.",
                    ),
                    ch("decline", "Not like this", text = "You hand the form back. The clerk looks relieved for reasons you cannot name."),
                ),
            ),
        )
        b.event(
            LifeEventDef(
                Evt.HOST_ASKS_LEAVE, Tier.MEDIUM,
                "{npc.host} has started clearing their throat before speaking to {name}.",
                roles = listOf(req(Slot.HOST, Role.FRIEND, required = true)),
                conditions = listOf(HasFlag(Flag.HOME_FRIEND)),
                stillValid = listOf(HasFlag(Flag.HOME_FRIEND)),
                weight = 0.0,
                choices = listOf(
                    ch(
                        "stay", "Stay, since you are close",
                        visible = listOf(NpcAttitudeBetween(Slot.HOST, min = 6)),
                        ok = listOf(ChangeAttitudeOf(Slot.HOST, 1), Remember(Slot.HOST, "owes_host", 2)),
                        text = "'Stay as long as you need.' They mean it. That is the debt.",
                    ),
                    ch(
                        "more_time", "Ask for a little more time",
                        check = SkillCheck(Skills.RAPPORT, 7),
                        ok = listOf(Schedule(Evt.HOST_ASKS_LEAVE, 2), ChangeAttitudeOf(Slot.HOST, -1)),
                        fail = listOf(ChangeAttitudeOf(Slot.HOST, -2), evict()),
                        text = "Two more weeks. The sofa has become a negotiation.",
                        failText = "They do not shout. They hold the door open.",
                    ),
                    ch("leave", "Move out", ok = listOf(evict()), text = "You part friends, which is a thing people say."),
                ),
            ),
        )
        b.reaction(
            NpcReactionDef(
                id = "host_calls_favour",
                who = req(Slot.HOST, Role.FRIEND),
                act = NpcAct.Raise(Evt.HOST_FAVOUR),
                conditions = listOf(NpcRemembers(Slot.HOST, "owes_host", 2, 24)),
                chance = 0.15, cooldownMonths = 12,
            ),
        )
        b.event(
            LifeEventDef(
                Evt.HOST_FAVOUR, Tier.MEDIUM,
                "{npc.host} remembers the sofa. {npc.host} would like a favour, and has already decided it is small.",
                roles = listOf(req(Slot.HOST, Role.FRIEND, required = true)),
                stillValid = listOf(NpcPresent(Slot.HOST)),
                weight = 0.0,
                choices = listOf(
                    ch(
                        "do", "Do it",
                        check = SkillCheck(Skills.ADAPTABILITY, 7),
                        ok = listOf(ChangeAttitudeOf(Slot.HOST, 2), Remember(Slot.HOST, "repaid", 2)),
                        fail = listOf(ChangeAttitudeOf(Slot.HOST, -1), AddMoney(-50)),
                        text = "It was small. It cost a weekend and a part of your opinion of yourself.",
                        failText = "It went wrong, not criminally, but in a way you'll be paying for.",
                    ),
                    ch("refuse", "Refuse", ok = listOf(ChangeAttitudeOf(Slot.HOST, -3)), text = "'Of course,' they say, in the voice of a closed ledger."),
                ),
            ),
        )
    }

    private fun people(b: LifeContentBuilder) {
        b.reaction(
            NpcReactionDef(
                id = "friend_offers_couch",
                who = req(Slot.HOST, Role.FRIEND, minAttitude = 3),
                act = NpcAct.Offer(
                    OpenSpec(
                        Act.COUCH_SURF, Rarity.UNCOMMON, 3, "friend", Slot.HOST, LossRule.END,
                        "{npc.host}: 'You can crash at mine. Just for a bit.'",
                    ),
                ),
                conditions = listOf(HasFlag(Flag.HOMELESS) or MoneyBetween(max = 0), !HasFlag(Flag.HOME_FRIEND)),
                chance = 0.3, cooldownMonths = 6,
            ),
        )
    }

    private fun loan(b: LifeContentBuilder) {
        b.opportunity(
            OpportunityGen(
                "gen_loan",
                OpenSpec(Act.BANK_LOAN, Rarity.COMMON, 4, "bank", text = "A bank leaflet: 'Money is closer than you think.'"),
                conditions = listOf(
                    AgeBetween(18, 60), MoneyBetween(max = 50),
                    !HasFlag(Flag.IN_DEBT), HasFlag(Flag.REGISTERED),
                ),
                cooldownMonths = 6,
            ),
        )
        b.activity(
            activity(
                Act.BANK_LOAN, "Take a loan", "money", 1,
                slotCost = 0,
                check = SkillCheck(Skills.RAPPORT, 7),
                onSuccess = listOf(
                    AddMoney(400), SetFlag(Flag.IN_DEBT),
                    Schedule(Evt.LOAN_COLLECTOR, 4, MissedPolicy.POSTPONE, 3),
                ),
                text = "Four hundred in cash. The smile of the clerk is a fixed-rate smile.",
                failText = "'Come back with a guarantor.' You have never met a guarantor.",
            ),
        )
        b.event(
            LifeEventDef(
                Evt.LOAN_COLLECTOR, Tier.MEDIUM,
                "Two men with polite faces have come about the loan. They compliment {name}'s door.",
                conditions = listOf(HasFlag(Flag.IN_DEBT)),
                stillValid = listOf(HasFlag(Flag.IN_DEBT)),
                weight = 0.0,
                choices = listOf(
                    ch(
                        "pay", "Pay it off",
                        enabled = listOf(MoneyBetween(min = 450)),
                        locked = "Needs 450",
                        ok = listOf(AddMoney(-450), ClearFlag(Flag.IN_DEBT)),
                        text = "They count it twice and thank you for your 'understanding'.",
                    ),
                    ch(
                        "stall", "Stall them",
                        check = SkillCheck(Skills.RAPPORT, 8),
                        ok = listOf(Schedule(Evt.LOAN_COLLECTOR, 3, MissedPolicy.POSTPONE, 3)),
                        fail = listOf(ChangeStat(Stats.BODY, -10), ChangeStat(Stats.SPIRIT, -3), Schedule(Evt.LOAN_COLLECTOR, 2)),
                        text = "'Three months.' 'Two.' 'Three.' They leave you the three.",
                        failText = "They stop being polite in exactly one sentence.",
                    ),
                ),
            ),
        )
    }
}
