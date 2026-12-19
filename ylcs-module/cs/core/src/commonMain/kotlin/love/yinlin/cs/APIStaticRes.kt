package love.yinlin.cs

import love.yinlin.reflect.metaSimpleClassName

open class APIStaticRes private constructor(name: String?, parent: APIStaticRes?) {
    companion {
        const val SERVER_STATIC_RESOURCE_ROOT = "resources"
    }

    constructor() : this(SERVER_STATIC_RESOURCE_ROOT, null)
    constructor(parent: APIStaticRes) : this(null, parent)
    constructor(parent: APIStaticRes, name: String) : this(name, parent)

    val path: String = when {
        parent == null -> SERVER_STATIC_RESOURCE_ROOT
        name != null -> "$parent/$name"
        else -> "$parent/${this.metaSimpleClassName.lowercase()}"
    }

    override fun toString(): String = path
}
