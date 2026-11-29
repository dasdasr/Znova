package com.znova.sim.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer

/** Typed handle for one kind of per-entity data. Only the module that declares it knows what is inside. */
class ComponentKey<T : Any>(val id: String, val serializer: KSerializer<T>) {
    override fun toString(): String = "component:$id"
}

inline fun <reified T : Any> componentKey(id: String): ComponentKey<T> = ComponentKey(id, serializer<T>())

/** Typed directed edge between two entities with a payload. */
class RelationKey<T : Any>(val id: String, val serializer: KSerializer<T>) {
    override fun toString(): String = "relation:$id"
}

inline fun <reified T : Any> relationKey(id: String): RelationKey<T> = RelationKey(id, serializer<T>())

/** The only way to end a life. There is no default: a module must declare every reason it can use. */
@JvmInline
value class EndReason(val code: String)
