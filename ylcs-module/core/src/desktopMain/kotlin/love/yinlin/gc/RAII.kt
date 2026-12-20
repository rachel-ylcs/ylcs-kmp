package love.yinlin.gc

import java.lang.ref.Cleaner

class RAII(constructor: () -> Long, private val destructor: (Long) -> Unit) : Runnable {
    companion {
        internal val cleaner: Cleaner = Cleaner.create()
    }

    internal val handle: Long = constructor()
    override fun run() = destructor(handle)
}
