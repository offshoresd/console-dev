package com.console.framework.core.manifest

import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/**
 * Ed25519 验签（01 §8.1 / 02 §8）：signature.sig 覆盖 manifest.json 的规范化字节
 * （key 排序、无空白）。
 */
object Ed25519Verifier {

    /** 规范化 JSON：递归排序 key，去空白，数组保序。 */
    fun canonicalBytes(json: String): ByteArray {
        val normalized = canonicalize(JSONObject(json))
        return normalized.toByteArray(Charsets.UTF_8)
    }

    private fun canonicalize(obj: JSONObject): String {
        val keys = obj.keys().asSequence().toList().sorted()
        val sb = StringBuilder("{")
        var first = true
        for (k in keys) {
            if (!first) sb.append(',')
            first = false
            sb.append(JSONObject.quote(k)).append(':')
            sb.append(canonicalizeValue(obj.opt(k)))
        }
        sb.append('}')
        return sb.toString()
    }

    private fun canonicalizeValue(value: Any?): String = when (value) {
        null, JSONObject.NULL -> "null"
        is JSONObject -> canonicalize(value)
        is JSONArray -> {
            val sb = StringBuilder("[")
            for (i in 0 until value.length()) {
                if (i > 0) sb.append(',')
                sb.append(canonicalizeValue(value.opt(i)))
            }
            sb.append(']')
            sb.toString()
        }
        is Boolean -> value.toString()
        is Number -> value.toString()
        else -> JSONObject.quote(value.toString())
    }

    /** 用 X.509 DER 公钥字节验签。 */
    fun verify(publicKeyDer: ByteArray, message: ByteArray, signature: ByteArray): Boolean {
        return try {
            val key: PublicKey = KeyFactory.getInstance("Ed25519")
                .generatePublic(X509EncodedKeySpec(publicKeyDer))
            val sig = Signature.getInstance("Ed25519")
            sig.initVerify(key)
            sig.update(message)
            sig.verify(signature)
        } catch (e: Exception) {
            false
        }
    }

    /** 白名单校验：任一公钥验签通过即接受。 */
    fun verifyAgainstWhitelist(
        whitelist: List<ByteArray>,
        message: ByteArray,
        signature: ByteArray,
    ): Boolean = whitelist.any { verify(it, message, signature) }
}
