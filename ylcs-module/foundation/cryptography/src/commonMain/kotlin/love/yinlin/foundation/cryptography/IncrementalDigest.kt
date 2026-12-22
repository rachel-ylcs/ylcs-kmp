package love.yinlin.foundation.cryptography

import love.yinlin.io.IncrementalSession

interface IncrementalDigest<in Input, out Result> : Digest {
    fun newDigest(): IncrementalSession<Input, Result>
}
