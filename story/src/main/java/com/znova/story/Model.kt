package com.znova.story

import kotlin.random.Random

/** What a position or hobby lets you physically do. Options appear from access, not from XP thresholds. */
enum class Access(val label: String) {
    MEDICINE("the medicine cabinet"), PRESS("a printing press"), ARCHIVE("the archive"),
    KEYS("keys to other people's offices"), WORKSHOP("a workshop"), STAMPS("official stamps"),
    PARTY("the Committee's corridors"), RADIO("a radio set"), BORDER("trips abroad")
}

enum class Skill { HANDS, MIND, TALK, BODY }

/** Character is never picked from a menu. It is the sum of what you did. Range -10..10. */
enum class Axis(val low: String, val high: String) {
    MERCY("cold", "soft-hearted"), NERVE("cautious", "reckless"), HONESTY("slippery", "straight"),
    ORDER("defiant", "loyal"), AMBITION("content", "hungry")
}

data class Job(
    val id: String, val title: String, val pay: Int, val access: Set<Access>,
    val skill: Skill, val need: Int = 0, val rank: Int = 0,
)

object Jobs {
    val all = listOf(
        Job("cleaner", "night cleaner at the Ministry annex", 5, setOf(Access.KEYS), Skill.BODY),
        Job("loader", "loader at the freight yard", 7, setOf(Access.WORKSHOP), Skill.BODY),
        Job("fitter", "fitter at the Red Lathe works", 9, setOf(Access.WORKSHOP), Skill.HANDS, 3),
        Job("typesetter", "typesetter at the district paper", 9, setOf(Access.PRESS), Skill.HANDS, 3),
        Job("orderly", "orderly at City Hospital No. 2", 6, setOf(Access.MEDICINE), Skill.BODY),
        Job("doctor", "doctor at City Hospital No. 2", 14, setOf(Access.MEDICINE, Access.STAMPS), Skill.MIND, 6),
        Job("clerk", "records clerk", 8, setOf(Access.ARCHIVE, Access.STAMPS), Skill.MIND, 3),
        Job("instructor", "Committee instructor", 13, setOf(Access.PARTY, Access.STAMPS), Skill.TALK, 4, 1),
        Job("secretary", "district secretary", 22, setOf(Access.PARTY, Access.STAMPS, Access.ARCHIVE), Skill.TALK, 5, 2),
        Job("chairman", "head of the region", 35, setOf(Access.PARTY, Access.STAMPS, Access.ARCHIVE, Access.BORDER), Skill.TALK, 6, 3),
        Job("attache", "trade mission clerk abroad", 18, setOf(Access.BORDER, Access.STAMPS), Skill.TALK, 5),
    ).associateBy { it.id }
}

enum class Kind { KIN, PARTNER, FRIEND, NEIGHBOUR, BOSS, OFFICER, DISSIDENT, DEALER, OFFICIAL, STRANGER }

/** A person with their own temper. They act on what they know, whether you look or not. */
class Person(
    val id: Int, val name: String, var kind: Kind, var work: String,
    var liking: Int, val loyalty: Int, val greed: Int, val courage: Int,
) {
    var alive = true
    var jailedUntil = 0
    var owesYou = 0
    var youOwe = 0
    var secret: String? = null
    var secretKnown = false
    fun free(month: Int) = alive && jailedUntil <= month
    val tag get() = "$name, $work"
}

/** Something that really happened. It remembers who knows and what it grew out of. */
class Fact(
    val id: Int, val month: Int, val text: String, val heat: Int, val cause: Int?,
) {
    val knowers = mutableSetOf<Int>()
    var filed = false
    var spent = false
}

class Hobby(val id: String, val title: String) { var level = 1; var months = 0 }

data class Entry(val month: Int, val text: String, val big: Boolean = false)

class Option(
    val label: String,
    /** Plain words: what this stands on and what can go wrong. Shown under the button, no confirm dialog. */
    val note: String = "",
    val run: Game.() -> String,
)

class Scene(
    val key: String, val title: String, val text: String,
    /** "Why is this happening": the causes, in the player's language. */
    val because: List<String>, val options: List<Option>,
)

class Life(val seed: Long) {
    val rng = Random(seed)
    var month = 0
    var age = 18
    var money = 20
    var health = 90
    var strain = 10
    var job: Job? = null
    var hobby: Hobby? = null
    var prisonUntil = 0
    var record = false
    var informer = false
    var circle = false
    var foreignContact = false
    var ending: String? = null
    val skills = Skill.entries.associateWith { 1 }.toMutableMap()
    val axes = Axis.entries.associateWith { 0 }.toMutableMap()
    val people = mutableListOf<Person>()
    val facts = mutableListOf<Fact>()
    val log = mutableListOf<Entry>()
    /** World pressure. Rulers (including you) can move it. */
    var repression = 4
    var scarcity = 4

    val year get() = 1958 + month / 12
    val access: Set<Access>
        get() = if (month < prisonUntil) emptySet()
        else (job?.access ?: emptySet()) + if (hobby?.id == "radio" && hobby!!.level >= 3) setOf(Access.RADIO) else emptySet()
    /** Evidence the Service actually holds. Transparent: every point is a concrete fact. */
    val dossier get() = facts.filter { it.filed && !it.spent }
    val suspicion get() = dossier.sumOf { it.heat }
}
