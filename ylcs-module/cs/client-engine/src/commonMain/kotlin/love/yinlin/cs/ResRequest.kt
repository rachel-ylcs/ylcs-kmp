package love.yinlin.cs

val APIRes.url: String get() = "${ClientEngine.baseUrl}/$this"

val APIStaticRes.url: String get() = "${ClientEngine.baseUrl}/$this"
