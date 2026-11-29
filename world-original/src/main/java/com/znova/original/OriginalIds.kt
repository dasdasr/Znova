package com.znova.original

import com.znova.engine.core.ActivityId
import com.znova.engine.core.EventId
import com.znova.engine.core.FlagKey
import com.znova.engine.core.RoleKey
import com.znova.engine.core.TagKey

object Act {
    val JOB_HUNT = ActivityId("job_hunt")
    val JOB_FACTORY = ActivityId("job_factory")
    val JOB_SHOP = ActivityId("job_shop")
    val JOB_CLERK = ActivityId("job_clerk")
    val TRAIN = ActivityId("train")
    val SELF_STUDY = ActivityId("self_study")
    val REST = ActivityId("rest")
    val JOB_ODD = ActivityId("job_odd")
    val MOVE_TO_PARENTS = ActivityId("move_to_parents")
    val RENT_ROOM = ActivityId("rent_room")
    val COUCH_SURF = ActivityId("couch_surf")
    val BANK_LOAN = ActivityId("bank_loan")
}

object Evt {
    val BOSS_NOTICES = EventId("boss_notices")
    val LAYOFF = EventId("layoff")
    val STRIKE_TALK = EventId("strike_talk")
    val COLLEAGUE_TIP = EventId("colleague_tip")
    val SCAM_RECRUITER = EventId("scam_recruiter")
    val RENT_ARREARS = EventId("rent_arrears")
    val HOMELESS_NIGHT = EventId("homeless_night")
    val STATE_DORM_OFFER = EventId("state_dorm_offer")
    val HOST_ASKS_LEAVE = EventId("host_asks_leave")
    val LOAN_COLLECTOR = EventId("loan_collector")
    val COMPANY_TROUBLE = EventId("company_trouble")
    val GRUDGE = EventId("grudge")
    val HOST_FAVOUR = EventId("host_favour")
}

/** NPC roles: who a person is. */
object Role {
    val FRIEND = RoleKey("friend")
    val COLLEAGUE = RoleKey("colleague")
    val PARENT = RoleKey("parent")
}

/** Scene slots: who plays a part in this activity or event. Not the same as a role. */
object Slot {
    val COLLEAGUE = RoleKey("colleague")
    val PARENT = RoleKey("parent")
    val HOST = RoleKey("host")
}

object Flag {
    val EMPLOYED = FlagKey("employed")
    val FIRED = FlagKey("fired")
    val HOME_PARENTS = FlagKey("home_parents")
    val HOME_RENT = FlagKey("home_rent")
    val HOME_DORM = FlagKey("home_dorm")
    val HOME_FRIEND = FlagKey("home_friend")
    val HOMELESS = FlagKey("homeless")
    val REGISTERED = FlagKey("registered")
    val IN_DEBT = FlagKey("in_debt")
    val COMPANY_TROUBLE = FlagKey("company_trouble")
    val PROTECTED = FlagKey("protected")
    val INFORMER = FlagKey("informer")
}

object Tag {
    val REBEL = TagKey("rebel")
}

/** LifeScenario ids (start presets inside this game). */
object Scn {
    const val YOUNG_ADULT = "young_adult"
}
