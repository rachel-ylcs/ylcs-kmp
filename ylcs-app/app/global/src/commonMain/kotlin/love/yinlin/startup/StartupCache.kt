package love.yinlin.startup

import androidx.compose.runtime.Stable
import love.yinlin.compose.cache.DiskCache
import love.yinlin.coroutines.Coroutines
import love.yinlin.foundation.NetClient
import love.yinlin.foundation.StartupID
import love.yinlin.foundation.StartupPool
import love.yinlin.foundation.SyncStartup
import love.yinlin.foundation.SyncStartupFactory
import love.yinlin.foundation.digest.Murmur3Base26Digest
import love.yinlin.foundation.fs.File

@Stable
class StartupCache(pool: StartupPool, cachePath: File) : SyncStartup(pool) {
    class Factory(private val cachePath: File) : SyncStartupFactory<StartupCache>() {
        override val id: String = StartupID<StartupCache>()
        override fun build(pool: StartupPool): StartupCache = StartupCache(pool, cachePath)
    }

    private val diskCache = DiskCache<String>(cachePath = cachePath, key = Murmur3Base26Digest::encode) { source, sink ->
        Coroutines.io {
            require(NetClient.File.download(source, sink)) { "下载失败" }
        }
    }

    suspend fun store(url: String): File? = diskCache.store(url)
    suspend fun loadByteArray(url: String): ByteArray? = diskCache.loadByteArray(url)
}
