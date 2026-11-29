package com.znova.story

/**
 * The heart of variety. A scene is not written whole. It is assembled:
 *   WHO needs  x  WHAT they need  x  WHAT YOU CAN REACH (job, hobby, people, secrets, money).
 * The same need gives a cleaner, a doctor and a secretary different lives.
 */
class Needs(private val g: Game) {
    enum class What { CURE, MONEY, PAPERS, SHELTER, WORDS, QUOTA }

    private val reasons = mapOf(
        What.CURE to listOf(
            "has a mother who stopped recognising the stairs",
            "needs something to sleep; since the quarry they have not",
            "must pass a factory medical with lungs that will not pass",
            "needs a drug the pharmacies have not seen since spring",
            "has a child with a fever that will not break",
            "has a wound they cannot show a doctor"
        ),
        What.MONEY to listOf(
            "needs a bribe to get a child into the institute",
            "broke a state-owned lens worth half a year's pay",
            "wants to buy the last place on a list for a flat",
            "owes money to people who do not send letters",
            "has to bury someone properly and cannot",
            "lost a month's pay at cards"
        ),
        What.PAPERS to listOf(
            "was born in a village that officially never existed",
            "has a diploma from a school that has since been purged",
            "needs a marriage certificate dated two years ago",
            "needs a residence permit by Friday or goes back to the village",
            "needs a clean reference; the old one mentions a camp",
            "must have a travel pass to see a dying sister"
        ),
        What.SHELTER to listOf(
            "deserted from the border troops in house slippers",
            "is hiding from a husband who works for the Service",
            "came back from the north without the paper that says they may",
            "cannot sleep at home tonight and will not say why",
            "walked out of a labour settlement without asking",
            "was thrown out with two suitcases and a cello"
        ),
        What.WORDS to listOf(
            "photographed the tanks on Harbour Street",
            "has a dead engineer's notes saying the dam will crack",
            "wrote a song the whole district would sing if it ever got out",
            "has the names of people killed in the quarry strike and wants them read by someone",
            "wants the truth about the poisoned reservoir to get out",
            "has a banned novel in one typed copy"
        ),
        What.QUOTA to listOf(
            "has forty tractors on paper and nine in the yard",
            "let a boiler certificate lapse and the commission arrives Friday",
            "must show a visiting delegation a full shop with empty shelves",
            "will be sacked unless the monthly plan is met by Monday",
            "has an inspection coming and a hole in the books",
            "promised the ministry a machine that does not work"
        ),
    )

    private val told = HashSet<String>()
    private val asked = HashSet<Int>()

    private fun reaches(p: Person, what: What) = when (what) {
        What.CURE -> p.work == "pharmacist" || p.kind == Kind.DEALER
        What.MONEY -> p.kind == Kind.DEALER || p.kind == Kind.BOSS || p.kind == Kind.OFFICIAL
        What.PAPERS -> p.kind == Kind.OFFICIAL || p.kind == Kind.OFFICER
        What.SHELTER -> p.kind == Kind.DISSIDENT || p.kind == Kind.KIN || p.work == "dining-car waitress"
        What.WORDS -> p.kind == Kind.DISSIDENT || p.work == "projectionist"
        What.QUOTA -> p.kind == Kind.BOSS || p.kind == Kind.OFFICIAL || p.work == "mechanic"
    }

    fun spawn(): Scene? {
        val l = g.life
        val who = if (l.rng.nextDouble() < 0.25) g.meet(Kind.STRANGER) else g.present()
            .filter { it.kind != Kind.STRANGER && it.liking > -8 }.randomOrNull(l.rng) ?: return null
        if (who.kind == Kind.OFFICER) return null
        val pool = What.entries.filter {
            when (it) {
                What.QUOTA -> who.kind in listOf(Kind.BOSS, Kind.OFFICIAL, Kind.FRIEND)
                What.WORDS -> who.kind in listOf(Kind.DISSIDENT, Kind.FRIEND, Kind.STRANGER)
                else -> true
            } && g.ready("need:$it", 36) && reasons.getValue(it).any { line -> line !in told }
        }
        val what = pool.randomOrNull(l.rng) ?: return null
        val line = reasons.getValue(what).filter { it !in told }.randomOrNull(l.rng) ?: return null
        told += line
        val options = options(who, what)
        val because = buildList {
            add("${who.name} is ${relation(who)}.")
            if (who.owesYou > 0) add("They already owe you.")
            if (who.youOwe > 0) add("You owe them. Refusing will be remembered twice.")
            if (what == What.CURE && l.scarcity >= 6) add("Shortages are bad this year.")
            if (what == What.SHELTER && l.repression >= 6) add("Arrests are up this year.")
        }
        return Scene("need:$what", "${who.name}: ${what.name.lowercase()}", "${who.tag}, $line.", because, options)
    }

    private fun relation(p: Person) = when {
        p.kind == Kind.STRANGER -> "a stranger to you"
        p.liking >= 5 -> "close to you"
        p.liking <= -3 -> "someone who does not like you"
        else -> "someone you know"
    }

    private fun options(who: Person, what: What): List<Option> {
        val l = g.life
        val out = mutableListOf<Option>()
        val illegalHelp = what == What.SHELTER || what == What.WORDS

        fun helped(how: String, gratitude: Int = 3) {
            who.liking += gratitude
            if (who.youOwe > 0) who.youOwe-- else who.owesYou++
            if (who.kind == Kind.STRANGER) who.kind = if (what == What.WORDS) Kind.DISSIDENT else Kind.FRIEND
            g.shift(Axis.MERCY, 1)
            if (g.roll(30)) g.turns.echoLater(who, what, helped = true)
        }

        fun route(
            access: Access,
            label: String,
            skill: Skill,
            diff: Int,
            heat: Int,
            deed: String,
            win: String,
            lose: String
        ) {
            if (access !in l.access) return
            val (p, why) = g.odds(
                skill,
                diff,
                "nerve" to g.trait(Axis.NERVE) * 2,
                "repression" to -(l.repression - 4) * 3
            )
            out += Option(label, "Uses ${access.label}. $why") {
                val ok = roll(p)
                val seen =
                    listOfNotNull(who, if (!ok || roll(25)) anyOf(Kind.NEIGHBOUR, Kind.BOSS, Kind.FRIEND) else null)
                record(deed.replace("#", who.name), heat, seen)
                shift(Axis.NERVE, 1); shift(Axis.HONESTY, -1); life.strain += 10
                if (ok) {
                    helped(label); raise(skill); win
                } else {
                    who.liking += 1; life.strain += 15; lose
                }
            }
        }
        when (what) {
            What.CURE -> {
                route(
                    Access.MEDICINE,
                    "Take it from the cabinet",
                    Skill.HANDS,
                    4,
                    3,
                    "took hospital drugs for #",
                    "Two ampoules in your sock. It works.",
                    "You take the wrong box and the count is off. Someone will have to explain it."
                )
                route(
                    Access.WORKSHOP,
                    "Cook a substitute in the back room",
                    Skill.MIND,
                    6,
                    4,
                    "made drugs for # in a back room",
                    "It works. You now know how to make something people pay for.",
                    "It makes them worse. You will think about that colour for a long time."
                )
            }

            What.PAPERS -> route(
                Access.STAMPS,
                "Stamp it yourself",
                Skill.MIND,
                4,
                4,
                "forged papers for #",
                "The stamp comes down straight. A person now legally exists.",
                "The serial number is from the wrong year. It is on file with your initials."
            )

            What.WORDS -> {
                route(
                    Access.PRESS,
                    "Set it in type after hours",
                    Skill.HANDS,
                    5,
                    6,
                    "printed forbidden pages for #",
                    "Three hundred sheets by dawn. By Sunday strangers are quoting them.",
                    "The foreman finds a proof in the bin."
                )
                route(
                    Access.RADIO,
                    "Send it across the border at night",
                    Skill.MIND,
                    5,
                    6,
                    "broadcast #'s story abroad",
                    "A week later a foreign station reads it back, word for word.",
                    "The direction-finding van was closer than you thought."
                )
            }

            What.QUOTA -> {
                route(
                    Access.ARCHIVE,
                    "Lose the inconvenient pages",
                    Skill.MIND,
                    4,
                    3,
                    "altered the books for #",
                    "The hole is gone because the ledger it was in is gone.",
                    "One carbon copy survives, with your signature on the borrowing slip."
                )
                route(
                    Access.WORKSHOP, "Build it for real, three nights straight", Skill.HANDS, 6, 0, "saved #'s plan",
                    "It runs. Badly, loudly, but it runs.", "It runs for eleven minutes, ten short of the inspection."
                )
            }

            What.SHELTER -> route(
                Access.KEYS,
                "Hide them in an office nobody opens",
                Skill.BODY,
                4,
                5,
                "hid # inside a ministry building",
                "A wanted person sleeps under a portrait of the minister.",
                "The day shift finds a sock and a bread crust."
            )

            What.MONEY -> route(
                Access.KEYS,
                "Open a desk drawer that is not yours",
                Skill.HANDS,
                5,
                4,
                "stole from a ministry desk for #",
                "The envelope was a bribe, so nobody can report it missing.",
                "The drawer held marked notes."
            )
        }

        l.people.filter {
            it.free(l.month) && it.id != who.id && it.owesYou > 0 && it.id !in asked && reaches(
                it,
                what
            )
        }.maxByOrNull { it.liking }?.let { friend ->
            out += Option(
                "Ask ${friend.name}, ${friend.work}",
                "They owe you and can reach this. Once only; they learn what you are into."
            ) {
                asked += friend.id
                friend.owesYou--
                record("asked ${friend.name} to cover for ${who.name}", if (illegalHelp) 2 else 0, listOf(who, friend))
                helped("favour", 2); raise(Skill.TALK)
                "${friend.name} does it without looking at you. You are even."
            }
        }
        if (who.secret != null && who.secretKnown) out += Option(
            "Remind them what you know",
            "You know that ${who.name} ${who.secret}. Fear is not friendship."
        ) {
            who.liking -= 6; who.owesYou += 2; shift(Axis.MERCY, -3); shift(Axis.AMBITION, 2)
            record("blackmailed ${who.name}", 3, listOf(who))
            "${who.name} will do whatever you ask. And will wait."
        }

        val price = 12 + l.scarcity * 2
        if (what != What.WORDS && what != What.QUOTA && l.money >= price) {
            out += Option(
                if (what == What.MONEY) "Lend $price Zn" else "Pay someone to solve it ($price Zn)",
                "Costs money. Leaves little trace."
            ) {
                life.money -= price; helped("money", 2)
                if (what != What.MONEY) record("paid a fixer for ${who.name}", 1, listOf(who))
                "The money goes. The problem goes with it, for now."
            }
        }
        when (what) {
            What.SHELTER -> {
                val (p, why) = g.odds(Skill.TALK, 4, "repression" to -(l.repression - 4) * 5)
                out += Option("Take them into your room", "Neighbours may notice. $why that nobody does") {
                    val quiet = roll(p)
                    record("sheltered ${who.name}", 5, listOfNotNull(who, if (!quiet) anyOf(Kind.NEIGHBOUR) else null))
                    helped("shelter", 4); shift(Axis.ORDER, -2); life.strain += 15
                    if (quiet) "Eleven days of whispering. Then a note: 'I will not forget.'" else "On the third night a floorboard answers from the flat below."
                }
            }

            What.WORDS -> out += Option("Read it, remember it, tell a few people", "Small, but words travel") {
                record("passed on what ${who.name} told you", 3, listOf(who) + present().shuffled(life.rng).take(2))
                helped("words", 2); shift(
                Axis.ORDER,
                -2
            ); "By the end of the month you hear your own sentences from a stranger."
            }

            else -> {
                val (p, why) = g.odds(
                    Skill.TALK,
                    5,
                    "standing" to (l.job?.rank ?: 0) * 15,
                    "your name" to g.trait(Axis.HONESTY) * 3,
                    "criminal record" to if (l.record) -25 else 0
                )
                out += Option("Go through the proper window and argue", "Legal. $why") {
                    life.strain += 8; shift(Axis.ORDER, 1)
                    if (roll(p)) {
                        helped(
                            "official",
                            2
                        ); raise(Skill.TALK); "Four queues, two forms, one tantrum. It is done, legally."
                    } else {
                        who.liking -= 1; "'Come back after the holidays.' Which holidays, nobody knows."
                    }
                }
            }
        }
        if (illegalHelp && g.life.repression >= 3) out += Option(
            "Report this to the Service",
            "They go away. The Service remembers you were useful."
        ) {
            who.jailedUntil = life.month + 36; who.liking = -10
            val f = record("informed on ${who.name}", 0, listOf(who))
            life.dossier.firstOrNull()?.spent = true
            shift(Axis.ORDER, 3); shift(Axis.MERCY, -3); life.strain += 12
            if (roll(50)) turns.revengeLater(who, f)
            "${who.name} is taken on a Tuesday. A lieutenant shakes your hand a little too long."
        }
        out += Option("Say no", if (who.youOwe > 0) "You owe them." else "Costs nothing today.") {
            who.liking -= if (who.youOwe > 0) 6 else 2
            who.youOwe = 0
            if (roll(25)) turns.echoLater(who, what, helped = false)
            shift(Axis.MERCY, -1); shift(Axis.NERVE, -1)
            if (what == What.SHELTER && roll(30)) {
                who.jailedUntil = life.month + 24; "A week later you hear ${who.name} was picked up at the station."
            } else "${who.name} nods as if they expected it."
        }
        return if (out.size > 5) out.take(4) + out.last() else out
    }
}
