package com.znova.story

/**
 * Turning points. None fires on "money >= X and skill >= Y". Each needs a SITUATION:
 * someone knows something, evidence piled up, a trait formed, a person is placed to act.
 */
class Turns(private val g: Game) {
    private data class Revenge(val month: Int, val victim: Int, val cause: Int)

    private val revenges = mutableListOf<Revenge>()

    internal fun revengeLater(p: Person, f: Fact) {
        revenges += Revenge(g.life.month + 40 + g.life.rng.nextInt(60), p.id, f.id)
    }

    private fun offer(key: String, cooldown: Int, max: Int, chance: Double, make: () -> Scene?) {
        if (g.ready(key, cooldown, max) && g.life.rng.nextDouble() < chance) g.push(make)
    }

    private data class Echo(val month: Int, val who: Int, val what: Needs.What, val helped: Boolean, val since: Int)

    private val echoes = mutableListOf<Echo>()

    internal fun echoLater(p: Person, what: Needs.What, helped: Boolean) {
        if (echoes.none { it.who == p.id }) echoes += Echo(
            g.life.month + 18 + g.life.rng.nextInt(80),
            p.id,
            what,
            helped,
            g.life.month
        )
    }

    private val echoTold = HashSet<String>()

    /** What became of the person depends on who they are (loyalty, greed, courage), not on a script. */
    private fun echo(e: Echo): Scene? {
        val p = g.person(e.who)
        if (!p.free(g.life.month)) return null
        val year = 1958 + e.since / 12
        val topic = when (e.what) {
            Needs.What.CURE -> "the medicine"; Needs.What.MONEY -> "the money"; Needs.What.PAPERS -> "the papers"
            Needs.What.SHELTER -> "the night they had nowhere to go"; Needs.What.WORDS -> "the pages"; Needs.What.QUOTA -> "the inspection"
        }
        val type = when {
            e.helped && p.loyalty >= 6 && p.courage >= 4 -> "rose"
            e.helped && p.greed >= 6 -> "again"
            e.helped && p.courage >= 6 -> "brave"
            e.helped -> "thanks"
            p.courage >= 5 -> "cold"
            else -> "broken"
        }
        if (!echoTold.add(type)) return null
        val because = listOf("In $year you ${if (e.helped) "helped" else "refused"} ${p.name} with $topic.")
        return when (type) {
            "rose" -> Scene(
                "echo:rose",
                "${p.name} has an office now",
                "A car stops. ${p.name} has done very well. 'I remember $topic. Come and work near me. Or ask for something else.'",
                because,
                listOf(
                    Option("Take the post at their side", "Power, and their enemies") {
                        p.kind = Kind.OFFICIAL; p.work = "ministry department head"; life.job =
                        Jobs.all.getValue("instructor"); shift(
                        Axis.AMBITION,
                        3
                    ); shift(Axis.ORDER, 2); "You get a desk, a telephone and ${p.name}'s enemies."
                    },
                    Option("Ask them to clean your file", "Uses the favour") {
                        p.kind = Kind.OFFICIAL; p.work = "ministry department head"; life.dossier.forEach {
                        it.spent = true
                    }; life.record = false; "Somewhere a folder gets thinner."
                    },
                    Option("Ask for nothing", "Keep them owing you") {
                        p.kind = Kind.OFFICIAL; p.work = "ministry department head"; p.owesYou += 2; shift(
                        Axis.HONESTY,
                        1
                    ); "'That is the most expensive answer,' they say."
                    },
                )
            )

            "again" -> Scene(
                "echo:again",
                "${p.name} again",
                "'It went so well last time.' Now they want to do it as a business, with you as the supplier.",
                because,
                listOf(
                    Option("Go into business", "Steady money. Many witnesses.") {
                        life.money += 80; shift(
                        Axis.AMBITION,
                        3
                    ); shift(Axis.HONESTY, -3); record(
                        "ran a black-market trade with ${p.name}",
                        6,
                        listOf(p, meet(Kind.DEALER, "their buyer"))
                    ); "By autumn you have a second coat and a buyer you do not like."
                    },
                    Option("Once more, then never", "") {
                        life.money += 25; record(
                        "did one more deal with ${p.name}",
                        3,
                        listOf(p)
                    ); "Once more is a long phrase."
                    },
                    Option(
                        "Shut the door",
                        "They resent being refused now"
                    ) { p.liking -= 6; "'So you are better than me,' they say through the keyhole." },
                )
            )

            "brave" -> Scene(
                "echo:brave",
                "${p.name} returns the favour",
                "'Because of $topic I stopped being afraid. Now I am doing something, and there is room for you.'",
                because,
                listOf(
                    Option("Ask what exactly", "Hearing it is already knowing") {
                        p.kind = Kind.DISSIDENT; life.circle = true; shift(Axis.ORDER, -3); record(
                        "met ${p.name}'s people",
                        3,
                        listOf(p)
                    ); "Six people, one duplicator, no leader. You stay until morning."
                    },
                    Option("Beg them to stop", "") {
                        if (roll(50)) {
                            p.kind = Kind.FRIEND; shift(Axis.MERCY, 1); "They stop. They look smaller."
                        } else {
                            p.jailedUntil =
                                life.month + 48; life.strain += 20; "They do not stop. In spring you learn the sentence."
                        }
                    },
                    Option("Keep your distance", "") {
                        p.liking -= 2; shift(
                        Axis.NERVE,
                        -2
                    ); "You cross the street first. They notice."
                    },
                )
            )

            "thanks" -> Scene(
                "echo:thanks",
                "A parcel",
                "${p.name} has not forgotten $topic. Inside: smoked fish, a photograph and an offer to help whenever you ask.",
                because,
                listOf(
                    Option("Visit them", "A friend for hard years") {
                        p.kind =
                            Kind.FRIEND; p.liking += 3; p.owesYou++; life.strain -= 20; "You stay three days and sleep better than you have in a year."
                    },
                    Option("Send a postcard", "") { "Their answer takes a month and is four pages long." },
                )
            )

            "cold" -> Scene(
                "echo:cold",
                "${p.name} remembers",
                "They managed without you. Today you need their signature, and they are the one behind the window.",
                because,
                listOf(
                    Option("Apologise", g.odds(Skill.TALK, 5).second) {
                        if (roll(odds(Skill.TALK, 5).first)) {
                            p.liking = 2; "They sign, slowly, so you can watch."
                        } else {
                            life.strain += 15; life.money -= 20; "'Come back after the holidays.' You recognise the sentence."
                        }
                    },
                    Option("Go around them", "Costs money") {
                        life.money -= 25; shift(
                        Axis.HONESTY,
                        -1
                    ); "There is always another window, with a price."
                    },
                )
            )

            else -> Scene(
                "echo:broken",
                "News of ${p.name}",
                "Without help it went badly. They lost the flat and drink at the station now. They see you.",
                because,
                listOf(
                    Option(
                        "Take care of them now",
                        "Late, expensive, yours"
                    ) {
                        life.money -= 30; life.strain += 10; shift(Axis.MERCY, 3); p.liking =
                        6; p.owesYou++; "It takes a winter. They never mention the first time."
                    },
                    Option(
                        "Give them what is in your pocket",
                        ""
                    ) { life.money -= 8; "They count it and do not thank you." },
                    Option("Walk past", "") {
                        shift(
                            Axis.MERCY,
                            -3
                        ); life.strain += 8; "You think of your walking, how normal it looks."
                    },
                )
            )
        }
    }

    fun tick() {
        echoes.filter { it.month <= g.life.month }.forEach { e -> echoes.remove(e); g.push { echo(e) } }
        val l = g.life
        val job = l.job
        if (l.suspicion >= 12 - l.repression / 2) offer("summons", 36, 4, 0.25) { summons() }
        else if (l.suspicion >= 4) offer("warning", 96, 2, 0.04) { warning() }
        if (l.money < -25) offer("debt", 48, 3, 0.15) { debt() }
        if (l.hobby == null) offer("hobby", 60, 2, if (l.age < 30) 0.12 else 0.02) { findHobby() }
        else {
            val h = l.hobby!!
            h.months++
            if (h.months % 20 == 0 && h.level < 6) {
                h.level++; g.note("Your ${h.title}: you are noticeably better than a year ago.")
            }
            if (h.level >= 4) offer("stage", 120, 2, 0.03) { stage(h) }
        }
        if (l.facts.count { !it.spent && it.heat >= 3 && it.text.contains(Regex("printed|sheltered|hid|broadcast|passed|forged")) } >= 2 && !l.circle)
            offer("circle", 120, 1, 0.08) { circle() }
        if (l.circle) offer("action", 72, 2, 0.03) { action() }
        if ((l.suspicion >= 5 && !l.informer) || (Access.KEYS in l.access) || (Access.ARCHIVE in l.access))
            offer("recruit", 120, 1, 0.008) { recruit() }
        if ((Access.BORDER in l.access || Access.RADIO in l.access) && !l.foreignContact) offer(
            "foreign",
            50,
            2,
            0.03
        ) { foreign() }
        if (l.foreignContact) offer("cover", 36, 4, 0.04) { cover() }
        if (Access.KEYS in l.access || Access.ARCHIVE in l.access) offer("paper", 60, 3, 0.03) { foundPaper() }
        if (job == null) offer("work", 6, 99, 0.35) { jobOffer() } else offer("move", 72, 4, 0.02) { jobOffer() }
        if (job != null && job.rank in 1..2 && l.age >= 26) offer("contest", 60, 3, 0.04) { contest(job) }
        if (job?.id == "chairman") offer("decree", 48, 3, 0.06) { decree() }
        if (l.age in 20..38 && l.people.none { it.kind == Kind.PARTNER && it.alive }) offer(
            "romance",
            30,
            3,
            0.05
        ) { romance() }
        if (g.trait(Axis.NERVE) >= 4 && l.strain > 35) offer("impulse", 48, 3, 0.05) { impulse() }
        revenges.filter { it.month <= l.month }
            .forEach { r -> revenges.remove(r); g.push { revenge(r.victim, r.cause) } }
    }


    private fun summons(): Scene? {
        val l = g.life
        val held = l.dossier.sortedByDescending { it.heat }
        if (held.isEmpty()) return null
        val cover = (if (l.job != null) 10 else -15) +
            (if (l.people.any { it.kind == Kind.PARTNER && it.alive }) 8 else 0) +
            (if (l.record) -20 else 0) + g.trait(Axis.ORDER) * 3
        val (deny, why) = g.odds(Skill.TALK, 5, "ordinary life as cover" to cover, "evidence" to -l.suspicion * 2)
        val options = mutableListOf(
            Option("Deny everything", why) {
                if (roll(deny)) {
                    held.take(2).forEach {
                        it.spent = true
                    }; life.strain += 15; raise(Skill.TALK); "Six hours. You are a boring person with a boring life, and they believe it."
                } else arrest(held)
            },
            Option("Admit the smallest thing", "Burns the weakest evidence. Leaves a record.") {
                held.forEach { if (it.heat <= 3) it.spent = true }; held.first().spent = true
                life.record = true; shift(Axis.HONESTY, 1)
                if ((life.job?.rank ?: 0) > 0) {
                    life.job = Jobs.all["loader"]; "A reprimand, and your desk is gone. On Monday you load freight."
                } else "A reprimand on file. Some doors will now stay shut."
            },
        )
        val witness = l.people.filter { p -> p.free(l.month) && held.any { p.id in it.knowers } }.randomOrNull(l.rng)
        if (witness != null) options += Option(
            "Give them ${witness.name}",
            "${witness.name} knows what you did. If they are gone, so is the witness."
        ) {
            witness.jailedUntil = life.month + 48; witness.liking = -10
            held.forEach { it.spent = true }
            life.informer = true; shift(Axis.MERCY, -4); shift(Axis.ORDER, 2); life.strain += 25
            revengeLater(witness, record("gave ${witness.name} to the Service", 0, listOf(witness)))
            "You sign. The pen is very good. You will remember the pen."
        }
        val patron = l.people.firstOrNull {
            it.free(l.month) && it.owesYou > 0 && it.kind in listOf(
                Kind.OFFICIAL,
                Kind.OFFICER,
                Kind.BOSS
            )
        }
        if (patron != null) options += Option("Say a name: ${patron.name}", "They owe you and sit high enough.") {
            patron.owesYou--; held.forEach { it.spent = true }
            "A phone rings in the next room. The investigator stands up to apologise."
        }
        return Scene(
            "summons", "Room 36", "A paper under the door: appear at 9:00. Do not bring anyone.",
            listOf("The file holds ${held.size} thing(s) about you:") + held.take(4)
                .map { "• ${it.text} (${1958 + it.month / 12})" }, options
        )
    }

    private fun arrest(held: List<Fact>): String {
        val l = g.life
        val weight = l.suspicion
        held.forEach { it.spent = true }
        if (weight >= 18 && l.repression >= 7 && g.roll(25)) {
            g.die("Shot at ${l.age}. The family is told: ten years without right of correspondence."); return "The sentence takes four minutes."
        }
        val term = (weight * 2).coerceIn(8, 60)
        l.prisonUntil = l.month + term
        l.job = null; l.record = true; l.circle = l.circle && g.trait(Axis.ORDER) < 0
        return "The stamp falls: $term months. The evidence read aloud: ${held.take(3).joinToString("; ") { it.text }}."
    }

    internal fun cell(): Scene? {
        if (!g.ready("cell", 14, 3)) return null
        return Scene(
            "cell",
            "Barrack 4",
            "An old prisoner offers to teach you something. A guard offers you extra soup for conversation.",
            listOf("You are serving a sentence."),
            listOf(
                Option("Learn from the old man", "Mind or hands. You gain a friend outside.") {
                    raise(if (roll(50)) Skill.MIND else Skill.HANDS)
                    meet(Kind.DISSIDENT, "met in Barrack 4", 4); shift(Axis.ORDER, -2)
                    "He teaches by night. 'Never write down a name.'"
                },
                Option("Take the soup", "Health now. Others will find out.") {
                    life.health += 8; shift(Axis.HONESTY, -2); shift(Axis.ORDER, 2)
                    record("traded barrack talk for soup", 0, listOf(meet(Kind.DEALER, "met in Barrack 4", -2)))
                    "You eat slowly, facing the wall."
                },
                Option("Keep to yourself and survive", "Safe for your name, hard on the body.") {
                    life.health -= 6; raise(Skill.BODY); "You count days in groups of ten."
                },
            )
        )
    }

    internal fun released() {
        g.note("Released. The city has repainted its slogans.", true)
    }

    private fun warning(): Scene? {
        val l = g.life
        val ally = g.present().filter { it.liking >= 4 }.randomOrNull(l.rng) ?: return null
        val held = l.dossier.maxByOrNull { it.heat } ?: return null
        return Scene(
            "warning",
            "A word on the stairs",
            "${ally.tag}: 'Someone has been asking about you.'",
            listOf("The Service knows that you ${held.text}.", "${ally.name} likes you enough to risk telling."),
            listOf(
                Option("Lie low for a year", "Weak evidence goes cold. You let people down.") {
                    l.dossier.filter { it.heat <= 4 }.forEach { it.spent = true }
                    l.circle = false; shift(Axis.NERVE, -2); "You become the dullest person in the district."
                },
                Option("Clean up the trail", g.odds(Skill.MIND, 5).second) {
                    if (roll(odds(Skill.MIND, 5).first)) {
                        held.spent = true; "One thread fewer."
                    } else {
                        record("tried to destroy evidence", 3, listOf(ally)).filed =
                            true; "You are seen burning paper in August."
                    }
                },
                Option("Change nothing", "Brave, or tired.") { shift(Axis.NERVE, 2); "You thank them and go to work." },
            )
        )
    }

    private fun recruit(): Scene {
        val l = g.life
        val officer = g.anyOf(Kind.OFFICER) ?: g.meet(Kind.OFFICER)
        val pressure =
            if (l.suspicion >= 5) "A file with your name lies on the table, unopened." else "They know what your job lets you see."
        return Scene(
            "recruit",
            "Coffee with ${officer.name}",
            "'Nothing serious. Once a month you tell me what people say.' $pressure",
            listOf(if (l.suspicion >= 5) "They have evidence and would rather use you than jail you." else "Your position is useful to them."),
            listOf(
                Option("Agree", "File cleared, money monthly. People who find out will not forgive.") {
                    l.informer = true; l.dossier.forEach { it.spent = true }; officer.owesYou++; l.money += 20; shift(
                    Axis.ORDER,
                    3
                ); shift(Axis.HONESTY, -2)
                    record(
                        "reports weekly to ${officer.name}",
                        0,
                        listOf(officer)
                    ); "You choose a code name. One had already been chosen."
                },
                Option(
                    "Agree, and feed him nonsense",
                    g.odds(Skill.TALK, 6).second + " to keep it up. A double game."
                ) {
                    if (roll(odds(Skill.TALK, 6).first)) {
                        l.informer = true; l.dossier.forEach { it.spent = true }; shift(
                            Axis.NERVE,
                            2
                        ); raise(Skill.TALK); "Your reports are long, sincere and about nothing."
                    } else {
                        officer.liking -= 5; record("lied to the Service", 6, listOf(officer)).filed =
                            true; "Your report is compared with another one. There was another one."
                    }
                },
                Option("Refuse", "The lieutenant will not forget your face.") {
                    officer.liking -= 4; shift(Axis.HONESTY, 2); shift(
                    Axis.ORDER,
                    -2
                ); "'Of course.' The lieutenant pays for your coffee. That is worse."
                },
            )
        )
    }

    private fun foundPaper(): Scene? {
        val l = g.life
        val target = g.present().filter { it.secret != null && !it.secretKnown }.randomOrNull(l.rng) ?: return null
        return Scene(
            "paper", "A folder left open", "The name on it is one you know: ${target.name}.",
            listOf("Your access: ${l.access.joinToString { it.label }}."), listOf(
                Option("Read it", "Knowledge can be used later. For help, pressure or a rival.") {
                    target.secretKnown = true; shift(Axis.HONESTY, -1); "${target.name} ${target.secret}."
                },
                Option("Warn them it exists", "They will owe you. It is a crime.") {
                    target.owesYou++; target.liking += 5; shift(Axis.MERCY, 2)
                    record(
                        "warned ${target.name} about a file",
                        4,
                        listOf(target)
                    ); "${target.name} goes pale, then holds your hand for a long time."
                },
                Option("Close it", "Not your business.") { shift(Axis.NERVE, -1); "You mop around it." },
            )
        )
    }

    internal fun blackmail(p: Person, f: Fact): Scene? {
        if (f.spent || f.filed || !p.free(g.life.month)) return null
        val price = 25
        val options = mutableListOf(
            Option("Pay $price Zn", "They may come back.") {
                life.money -= price; if (roll(60)) f.spent = true; "They count it twice."
            },
            Option("Tell them to go ahead", "${p.courage}/10 nerve on their side. A coward bluffs.") {
                if (p.courage >= 5) {
                    f.filed = true; "They were not bluffing."
                } else {
                    f.spent = true; p.liking -= 3; shift(Axis.NERVE, 2); "They fold their hat and leave."
                }
            },
        )
        if (p.secretKnown) options += Option("Answer with what you know about them", "You know they ${p.secret}.") {
            f.spent = true; p.liking -= 4; raise(Skill.TALK); "Two people now keep two secrets, very politely."
        }
        return Scene(
            "blackmail",
            "${p.name} wants a word",
            "'I know you ${f.text}.'",
            listOf("They were there, or heard it from someone who was.", "They need money and do not like you much."),
            options
        )
    }


    private fun revenge(victimId: Int, causeId: Int): Scene? {
        val l = g.life
        val v = g.person(victimId)
        if (!v.alive) return null
        v.jailedUntil = 0
        val cause = l.facts.first { it.id == causeId }
        return Scene(
            "revenge:$victimId", "${v.name} is back", "Thinner, missing two teeth. Waiting by your door.",
            listOf("In ${1958 + cause.month / 12} you ${cause.text}."), listOf(
                Option(
                    "Tell the truth and ask forgiveness",
                    g.odds(Skill.TALK, 6, "your honesty" to g.trait(Axis.HONESTY) * 5).second
                ) {
                    if (roll(odds(Skill.TALK, 6, "your honesty" to trait(Axis.HONESTY) * 5).first)) {
                        v.liking = 0; shift(
                            Axis.MERCY,
                            2
                        ); "'I would have signed too,' they say. Neither of you believes it."
                    } else {
                        record(
                            "destroyed ${v.name}'s life, and everyone now knows",
                            2,
                            present().take(3)
                        ); life.strain += 20; "They tell the whole courtyard, slowly, with dates."
                    }
                },
                Option("Call the Service again", "It worked before.") {
                    v.jailedUntil = life.month + 120; shift(
                    Axis.MERCY,
                    -4
                ); life.strain += 15; "This time nobody shakes your hand."
                },
                Option("Step outside with them", g.odds(Skill.BODY, 5).second) {
                    if (roll(odds(Skill.BODY, 5).first)) {
                        life.strain += 10; shift(Axis.NERVE, 1); "It is short and ugly. They do not come back."
                    } else {
                        life.health -= 30; if (life.health <= 0) die("Died at ${life.age} in a stairwell. The neighbours heard nothing."); "You wake up on the landing."
                    }
                },
            )
        )
    }

    private fun debt(): Scene {
        val l = g.life
        val lender = g.anyOf(Kind.DEALER) ?: g.meet(Kind.DEALER)
        return Scene(
            "debt",
            "The numbers stopped adding up",
            "You owe the grocer, the landlady and three neighbours. ${lender.tag}, has heard.",
            listOf(
                "You are ${-l.money} Zn short.",
                l.job?.let { "A ${it.title} earns ${it.pay} Zn." } ?: "You have no job."),
            listOf(
                Option(
                    "Carry parcels for ${lender.name}",
                    "Clears the debt. You will not know what is inside."
                ) {
                    life.money = 30; lender.youOwe++; record(
                    "carried parcels for ${lender.name}",
                    5,
                    listOf(lender)
                ); shift(Axis.HONESTY, -2); "The first parcel ticks. It is a clock. The second one does not tick."
                },
                Option("Work double shifts", "Slow, legal, hard on the body") {
                    life.money =
                        0; life.strain += 35; life.health -= 5; raise(Skill.BODY); "You sleep on trams for most of a year."
                },
                Option("Sell what you have", "Your hobby goes with it") {
                    life.money = 5; life.hobby = null; shift(Axis.AMBITION, -2); "The room echoes."
                },
            )
        )
    }


    private fun circle(): Scene {
        val host = g.anyOf(Kind.DISSIDENT) ?: g.meet(Kind.DISSIDENT, liking = 3)
        val deeds = g.life.facts.filter { !it.spent && it.heat >= 3 }.takeLast(2)
        return Scene(
            "circle",
            "A kitchen with the curtains drawn",
            "${host.tag}: 'We have heard about you. You did not even know you were one of us.'",
            deeds.map { "Word got round that you ${it.text}." },
            listOf(
                Option("Sit down", "New people, new demands. Every meeting is evidence.") {
                    life.circle = true; host.liking += 4; shift(Axis.ORDER, -3); repeat(2) {
                    meet(
                        Kind.DISSIDENT,
                        "from the kitchen circle",
                        3
                    )
                }
                    record(
                        "joined ${host.name}'s circle",
                        3,
                        listOf(host)
                    ); "Tea, a banned poet, and an argument about methods that will matter later."
                },
                Option("'I only helped a person'", "True. They may not accept that.") {
                    shift(
                        Axis.NERVE,
                        -1
                    ); "They are disappointed but kind."
                },
            )
        )
    }

    private fun action(): Scene {
        val l = g.life
        val lead = g.anyOf(Kind.DISSIDENT) ?: g.meet(Kind.DISSIDENT, liking = 2)
        val violent = l.repression >= 6 && g.trait(Axis.ORDER) <= -5
        val options = mutableListOf(
            Option("Push for open petition, with names", "Brave and traceable.") {
                record("signed an open letter", 5, listOf(lead)).filed = true; shift(Axis.HONESTY, 2); repression(-1)
                "Forty signatures. Yours is the ninth. Foreign radio reads them in order."
            },
            Option(
                "Organise the strike at the works",
                g.odds(Skill.TALK, 6, "workshop trust" to if (Access.WORKSHOP in l.access) 20 else 0).second
            ) {
                val p = odds(Skill.TALK, 6, "workshop trust" to if (Access.WORKSHOP in life.access) 20 else 0).first
                record("organised a strike", 7, present().shuffled(life.rng).take(3)); shift(Axis.AMBITION, 2)
                if (roll(p)) {
                    repression(-2); raise(Skill.TALK); "The lathes stop. For nine days the city belongs to people in overalls."
                } else {
                    life.facts.last().filed = true; "Half the shift shows up. The trucks arrive for that half."
                }
            },
        )
        if (violent) options += Option(
            "Agree to the device at the depot",
            "People can die. There is no way back from this."
        ) {
            record("took part in the depot bombing", 12, listOf(lead)); shift(Axis.MERCY, -5); shift(
            Axis.NERVE,
            3
        ); life.strain += 40; repression(3)
            if (roll(55)) "A night watchman was inside. His name is in every paper. The city turns against you all."
            else {
                life.facts.last().filed = true; "It fails. The man who sold you the parts was theirs."
            }
        }
        options += Option("Leave the circle", "They will wonder who you talk to.") {
            life.circle = false; lead.liking -= 5; "You return the books."
        }
        return Scene(
            "action", "The circle splits", "${lead.name}: 'Reading is over. What do we do?'",
            listOf(
                "You are in the circle.",
                if (violent) "Repression is high and you have moved far from loyalty. Some now talk of violence." else "Repression: ${l.repression}/9."
            ), options
        )
    }

    private fun repression(d: Int) {
        g.life.repression = (g.life.repression + d).coerceIn(1, 9)
    }


    private fun foreign(): Scene = Scene(
        "foreign",
        "A man with good shoes",
        "'You hear things. We pay for things. You will never see me twice in the same hat.'",
        listOf("You have ${g.life.access.joinToString { it.label }}."),
        listOf(
            Option("Accept", "From now on your ordinary life is your armour.") {
                life.foreignContact = true; life.money += 60; shift(Axis.NERVE, 2); shift(Axis.ORDER, -2)
                record(
                    "took money from foreign intelligence",
                    7,
                    emptyList()
                ); "He leaves a tram ticket. The number is a date."
            },
            Option("Report him", "A loyal citizen. Maybe it was a test.") {
                shift(
                    Axis.ORDER,
                    3
                ); anyOf(Kind.OFFICER)?.let { it.liking += 4; it.owesYou++ }; life.dossier.firstOrNull()?.spent = true
                "'Good,' says the lieutenant. He does not seem surprised."
            },
            Option("Walk away", "Say nothing to anyone.") { "For a month you check shop windows." },
        )
    )

    private fun cover(): Scene {
        val l = g.life
        val watcher = g.anyOf(Kind.NEIGHBOUR, Kind.BOSS, Kind.PARTNER, Kind.FRIEND)
        val name = watcher?.name ?: "A colleague"
        val odd = listOf(
            "asks why you bought a second suitcase" to "bought a second suitcase",
            "saw you at the botanical garden during work hours" to "were at the garden in work hours",
            "wonders aloud how you afford that coat" to "own a coat above your pay",
            "found a tram ticket with numbers on it" to "keep coded tickets"
        ).random(l.rng)
        return Scene(
            "cover",
            "A small crack",
            "$name ${odd.first}.",
            listOf("You are working for people abroad.", "An odd detail is how people get caught."),
            listOf(
                Option(
                    "Have a boring, believable answer",
                    g.odds(
                        Skill.TALK,
                        5,
                        "steady job" to if (l.job != null) 15 else -20,
                        "strain" to -l.strain / 4
                    ).second
                ) {
                    if (roll(
                            odds(
                                Skill.TALK,
                                5,
                                "steady job" to if (life.job != null) 15 else -20,
                                "strain" to -life.strain / 4
                            ).first
                        )
                    ) {
                        life.strain += 6; life.money += 25; "They lose interest halfway through your answer. Perfect."
                    } else {
                        record("${odd.second}", 4, listOfNotNull(watcher)); life.strain += 12; "You explain too much."
                    }
                },
                Option(
                    "Go quiet for a while",
                    "No pay, no risk."
                ) { life.strain -= 10; "You water plants and attend meetings." },
                Option("End it", "They may not let you.") {
                    if (roll(60)) {
                        life.foreignContact = false; "No more tickets."
                    } else {
                        record("tried to leave foreign handlers", 6, emptyList()).filed =
                            true; "An anonymous letter reaches the Service."
                    }
                },
            )
        )
    }


    private fun jobOffer(): Scene? {
        val l = g.life
        val options = Jobs.all.values.filter {
            it.id != l.job?.id && it.rank <= 1 && g.skill(it.skill) >= it.need && !(l.record && (it.rank > 0 || it.id == "attache" || it.id == "clerk")) &&
                (it.id != "attache" || g.trait(Axis.ORDER) >= 2) && (it.id != "instructor" || g.trait(Axis.ORDER) >= 1) && (it.id != "doctor" || l.job?.id == "orderly")
        }
        if (options.isEmpty()) return null
        val job = options.random(l.rng)
        val via = g.present().filter { it.liking >= 2 }.randomOrNull(l.rng)
        return Scene(
            "move".takeIf { l.job != null } ?: "work",
            "A place opens",
            "${via?.name ?: "A notice"}: there is an opening: ${job.title}.",
            listOfNotNull(
                "Your ${job.skill.name.lowercase()} is enough.",
                via?.let { "${it.name} likes you and mentioned your name." },
                "It gives you: ${job.access.joinToString { it.label }}."
            ),
            listOf(
                Option("Take it", "${job.pay} Zn a month" + (l.job?.let { " instead of ${it.pay}" } ?: "")) {
                    life.job = job; via?.let { it.youOwe++ }; "New position: ${job.title}."
                },
                Option("Stay where you are", "Keep what you can reach now.") {
                    shift(
                        Axis.AMBITION,
                        -1
                    ); "Not this time."
                },
            )
        )
    }

    private fun contest(job: Job): Scene? {
        val l = g.life
        val up = if (job.rank == 1) Jobs.all.getValue("secretary") else Jobs.all.getValue("chairman")
        val rival = g.anyOf(Kind.OFFICIAL) ?: g.meet(Kind.OFFICIAL, "Committee rival", -3)
        val base = arrayOf(
            "ambition" to g.trait(Axis.AMBITION) * 3,
            "loyal name" to g.trait(Axis.ORDER) * 3,
            "your file" to -l.suspicion * 4,
            "record" to if (l.record) -30 else 0
        )

        fun win(msg: String): String {
            l.job = up; g.shift(Axis.AMBITION, 2); return "$msg You are now ${up.title}."
        }

        fun lose(): String {
            g.shift(Axis.AMBITION, -1)
            return if (l.repression >= 6 && g.roll(30)) {
                if (g.roll(20)) {
                    g.die("Killed at ${l.age} by a truck with no number plates, nine days after the plenum."); "You lose."
                } else {
                    g.record("was named a factional element", 8, listOf(rival)).filed =
                        true; "You lose, and ${rival.name} makes sure losing is a crime."
                }
            } else {
                l.job = Jobs.all["clerk"]; "You lose. They find you a quiet room with many folders."
            }
        }

        val fair = g.odds(Skill.TALK, 6, *base)
        val options = mutableListOf(
            Option(
                "Run on your work",
                fair.second
            ) { if (roll(fair.first)) win("The vote goes your way.") else lose() },
        )
        if (rival.secretKnown) options += Option(
            "Use the folder on ${rival.name}",
            "You know they ${rival.secret}. Nearly certain; they have friends."
        ) {
            shift(Axis.MERCY, -3); rival.jailedUntil = life.month + 30; revengeLater(
            rival,
            record("ruined ${rival.name} to get a post", 2, listOf(rival))
        )
            if (roll(85)) win("The plenum takes eleven minutes.") else lose()
        }
        val patron = l.people.firstOrNull { it.free(l.month) && it.owesYou > 0 }
        if (patron != null) {
            val p = g.odds(Skill.TALK, 5, *base, "patron" to 25)
            options += Option(
                "Lean on ${patron.name}",
                p.second
            ) { patron.owesYou--; patron.youOwe++; if (roll(p.first)) win("A phone call decides it.") else lose() }
        }
        options += Option("Step aside", "Alive, and smaller.") {
            rival.owesYou++; shift(
            Axis.AMBITION,
            -3
        ); "You congratulate ${rival.name} warmly."
        }
        return Scene(
            "contest",
            "The plenum",
            "The post of ${up.title} is open. ${rival.name} wants it too.",
            listOf("You are inside the Committee."),
            options
        )
    }

    private fun decree(): Scene {
        val l = g.life
        val jailed = l.people.firstOrNull { it.alive && it.jailedUntil > l.month }
        val options = mutableListOf(
            Option("Open the reserve warehouses", "Shortages fall. The capital notices.") {
                life.scarcity = (life.scarcity - 3).coerceAtLeast(1); shift(Axis.MERCY, 2); record(
                "spent the state reserve",
                4,
                present().take(1)
            ); "Oranges in February. People cry in the queue."
            },
            Option(
                "Order a campaign against 'parasites'",
                "The capital is pleased. People are not."
            ) { repression(2); shift(Axis.ORDER, 2); shift(Axis.MERCY, -3); "The lists are typed alphabetically." },
            Option("Loosen the censor", "A thaw you will answer for.") {
                repression(-3); shift(
                Axis.ORDER,
                -2
            ); record(
                "let banned things be printed",
                5,
                present().take(1)
            ); "A theatre stages a play about a man like you."
            },
        )
        if (jailed != null) options += Option(
            "Sign a release for ${jailed.name}",
            "One name. Someone will ask why that one."
        ) {
            jailed.jailedUntil = 0; jailed.owesYou += 2; jailed.liking = 6; record(
            "freed ${jailed.name} personally",
            3,
            present().take(1)
        ); "${jailed.name} comes home on a Thursday."
        }
        return Scene(
            "decree",
            "Papers for signature",
            "Your signature now changes other people's lives.",
            listOf("You head the region. Repression ${l.repression}/9, shortages ${l.scarcity}/9."),
            options.shuffled(l.rng).take(4)
        )
    }


    private fun findHobby(): Scene {
        val all = listOf(
            "boxing" to "boxing",
            "radio" to "radio tinkering",
            "accordion" to "accordion playing",
            "chess" to "chess",
            "pigeons" to "pigeon breeding"
        )
        val two = all.shuffled(g.life.rng).take(2)
        val invite = mapOf(
            "boxing" to "A gym smells of liniment and the coach needs a sparring partner.",
            "radio" to "A neighbour is throwing out a dead receiver.",
            "accordion" to "An accordion sits unclaimed after a wedding.",
            "chess" to "Old men in the park are one player short.",
            "pigeons" to "There is an empty loft on your roof."
        )
        return Scene(
            "hobby",
            "Something of your own",
            two.joinToString(" ") { invite.getValue(it.first) },
            listOf("Evenings are long. Choose once; it grows by itself."),
            two.map { (id, title) ->
                Option("Take up $title", "No clicking: it develops over the years") {
                    life.hobby = Hobby(id, title); "You take up $title."
                }
            } +
                Option(
                    "Evenings are for resting",
                    ""
                ) { life.strain -= 15; "You lie on the sofa and listen to the pipes." })
    }

    private fun stage(h: Hobby): Scene {
        val skill = when (h.id) {
            "boxing" -> Skill.BODY; "chess", "radio" -> Skill.MIND; "accordion" -> Skill.HANDS; else -> Skill.TALK
        }
        val event = when (h.id) {
            "boxing" -> "the national championship"; "chess" -> "the republic tournament"; "accordion" -> "a televised talent evening"; "radio" -> "the amateur radio olympiad"; else -> "the great pigeon race, with a camera crew"
        }
        val (p, why) = g.odds(skill, 5, "practice" to h.level * 6)
        return Scene(
            "stage",
            "They want you",
            "Someone puts your name forward for $event.",
            listOf("Years of ${h.title}: level ${h.level}/6."),
            listOf(
                Option("Go", why) {
                    if (roll(p)) {
                        record(
                            "became locally famous for ${h.title}",
                            0,
                            present()
                        ); present().forEach { it.liking++ }; life.money += 30; h.level++
                        if (h.level >= 6 && roll(50)) "You are sent to the Olympic-year international games. Your family sees you on a screen in a shop window." else "You are on television for forty seconds. For a year, people at the bakery know you."
                    } else {
                        life.strain += 10; "You lose in front of everyone, then drink with the winner."
                    }
                },
                Option("Stay home", "Fame is attention. Attention is questions.") {
                    shift(
                        Axis.AMBITION,
                        -2
                    ); "You listen to it on the radio."
                },
            )
        )
    }

    private fun romance(): Scene {
        val p = g.meet(Kind.PARTNER, liking = 4)
        return Scene(
            "romance",
            p.name,
            "${p.name}, ${p.work}, keeps ending up at the same tram stop as you.",
            listOf("People notice each other."),
            listOf(
                Option(
                    "Ask them out",
                    "A family is love, cover and someone to lose."
                ) { p.liking += 3; life.strain -= 10; "You marry the following spring with a borrowed ring." },
                Option("Stay alone", "Nobody to explain your nights to.") {
                    p.kind = Kind.STRANGER; "Eventually they take a different tram."
                },
            )
        )
    }

    /** A formed temper sometimes acts first. The player only deals with what comes after. */
    private fun impulse(): Scene? {
        val witnesses = g.present().shuffled(g.life.rng).take(2)
        if (witnesses.isEmpty()) return null
        val f = g.record("told a joke about the First Secretary in public", 4, witnesses)
        return Scene(
            "impulse",
            "You said it out loud",
            "Before you can stop yourself, the whole queue has heard the joke about the First Secretary.",
            listOf("You have become reckless, and you are worn thin."),
            listOf(
                Option("Laugh it off", g.odds(Skill.TALK, 4).second) {
                    if (roll(odds(Skill.TALK, 4).first)) {
                        f.spent = true; "'About a different secretary,' you say. It holds."
                    } else "Nobody else laughs."
                },
                Option("Leave at once", "") { shift(Axis.NERVE, -1); "You abandon your place and the sausages." },
                Option(
                    "Tell the second half",
                    "Why stop now?"
                ) {
                    witnesses.forEach { it.liking += if (it.loyalty < 5) 3 else -3 }; shift(
                    Axis.NERVE,
                    2
                ); shift(Axis.ORDER, -2); "It is even better than the first half."
                },
            )
        )
    }
}
