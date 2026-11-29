package com.znova.story

internal object Birth {
    private val first = listOf("Anton", "Vera", "Mikas", "Halina", "Ilko", "Danuta", "Pavel", "Zofia", "Kastus", "Irma",
        "Boris", "Lena", "Radek", "Olga", "Stefan", "Nadia", "Yurek", "Marta", "Gleb", "Agata", "Teodor", "Rasa")
    private val last = listOf("Kovalen", "Dravin", "Orlik", "Vaitkus", "Sobol", "Hrynko", "Marek", "Zielin", "Petrash",
        "Lipka", "Varga", "Kruk", "Bielawa", "Stankus", "Mazur", "Roshko")
    private val secrets = listOf("takes bribes in coffee tins", "has a brother who fled west", "falsified a war record",
        "keeps a second family across town", "sells hospital supplies", "once signed a denunciation of their own father")
    private val works = mapOf(
        Kind.KIN to listOf("tram driver", "seamstress", "retired teacher"),
        Kind.PARTNER to listOf("pharmacist", "telephone operator", "draughtsman"),
        Kind.FRIEND to listOf("mechanic", "student", "waiter", "boxer", "projectionist"),
        Kind.NEIGHBOUR to listOf("widow from flat 14", "house warden", "retired sergeant"),
        Kind.BOSS to listOf("shift chief", "department head"),
        Kind.OFFICER to listOf("Service lieutenant"),
        Kind.DISSIDENT to listOf("former lecturer", "stoker with two degrees"),
        Kind.DEALER to listOf("man at the flea market", "dining-car waitress"),
        Kind.OFFICIAL to listOf("housing inspector", "Committee deputy"),
        Kind.STRANGER to listOf("someone from the train"),
    )

    fun person(g: Game, kind: Kind, work: String? = null, liking: Int = 0): Person {
        val r = g.life.rng
        val taken = g.life.people.map { it.name }.toSet()
        var name: String
        do { name = "${first.random(r)} ${last.random(r)}" } while (name in taken)
        val p = Person(g.life.people.size + 1, name, kind, work ?: works.getValue(kind).random(r),
            liking + r.nextInt(-2, 3), r.nextInt(0, 10), r.nextInt(0, 10), r.nextInt(0, 10))
        if (r.nextDouble() < 0.35) p.secret = secrets.random(r)
        g.life.people.add(p)
        return p
    }

    /** Family background decides who you know, what you can do and where you start. */
    fun populate(g: Game) {
        val l = g.life
        val r = l.rng
        data class Home(val text: String, val job: String, val skill: Skill, val money: Int, val extra: Kind)
        val home = listOf(
            Home("Your mother mopped ministry floors for twenty years. She got you onto the night shift.", "cleaner", Skill.BODY, 10, Kind.OFFICIAL),
            Home("Your father is on the Red Lathe honour board. The works took you without questions.", "fitter", Skill.HANDS, 25, Kind.BOSS),
            Home("Your parents are teachers with too many books. A records office had a vacancy.", "clerk", Skill.MIND, 25, Kind.DISSIDENT),
            Home("Your uncle trades things that officially do not exist. Your day job is the freight yard.", "loader", Skill.TALK, 40, Kind.DEALER),
            Home("Your father came back from a camp and does not discuss it. Only the hospital would hire you.", "orderly", Skill.MIND, 5, Kind.DISSIDENT),
            Home("Your family are loyal Committee people. A desk was waiting for you.", "instructor", Skill.TALK, 35, Kind.OFFICER),
        ).random(r)
        l.job = Jobs.all.getValue(home.job)
        l.money = home.money
        repeat(3) { g.raise(home.skill) }
        repeat(4) { g.raise(Skill.entries.random(r)) }
        Axis.entries.forEach { l.axes[it] = r.nextInt(-2, 3) }
        person(g, Kind.KIN, liking = 6)
        person(g, Kind.FRIEND, liking = 4)
        person(g, Kind.NEIGHBOUR)
        person(g, Kind.BOSS)
        person(g, home.extra, liking = 2)
        g.note(home.text, true)
        g.note("${l.year}. You are 18, ${l.job!!.title}.", true)
    }
}
