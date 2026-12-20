package family.english.core

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * 부모 비밀번호(4자리)와 복구 코드.
 * 원문은 저장하지 않고 PBKDF2-HMAC-SHA256(솔트 포함) 해시만 저장한다.
 * 4자리는 경우의 수가 적으므로 연속 실패 시 잠시 잠근다([PIN_MAX_FAILURES], [PIN_LOCK_MS]).
 */
object ParentLock {
    private const val ITERATIONS = 100_000
    private const val KEY_BITS = 256
    private val random = SecureRandom()

    /** 헷갈리는 글자(0/O, 1/I/L)는 뺀 복구 코드용 문자 */
    private const val CODE_CHARS = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"

    fun isValidPin(pin: String): Boolean = pin.length == 4 && pin.all { it in '0'..'9' }

    /** 복구 코드 예: 7KQ4M-2XHPA */
    fun newRecoveryCode(): String {
        val raw = (1..10).map { CODE_CHARS[random.nextInt(CODE_CHARS.length)] }.joinToString("")
        return raw.substring(0, 5) + "-" + raw.substring(5)
    }

    private fun normalizeCode(code: String): String = code.uppercase().filter { it.isLetterOrDigit() }

    fun create(pin: String, recoveryCode: String, iterations: Int = ITERATIONS): ParentAuth {
        require(isValidPin(pin)) { "비밀번호는 숫자 4자리여야 합니다" }
        val salt = ByteArray(16).also(random::nextBytes)
        val rSalt = ByteArray(16).also(random::nextBytes)
        return ParentAuth(
            salt = b64(salt),
            hash = b64(derive(pin, salt, iterations)),
            iterations = iterations,
            recoverySalt = b64(rSalt),
            recoveryHash = b64(derive(normalizeCode(recoveryCode), rSalt, iterations)),
        )
    }

    fun checkPin(auth: ParentAuth, pin: String): Boolean =
        isValidPin(pin) && constantEquals(derive(pin, unb64(auth.salt), auth.iterations), unb64(auth.hash))

    fun checkRecovery(auth: ParentAuth, code: String): Boolean =
        constantEquals(derive(normalizeCode(code), unb64(auth.recoverySalt), auth.iterations), unb64(auth.recoveryHash))

    /** 잠겨 있으면 남은 밀리초, 아니면 0 */
    fun lockRemainingMs(s: AppState, now: Instant): Long =
        (s.pinGuard.lockedUntilEpochMs - now.toEpochMilli()).coerceAtLeast(0)

    /**
     * 비밀번호 확인 + 실패 횟수 기록.
     * @return (확인 결과, 새 상태)
     */
    fun verify(s: AppState, now: Instant, pin: String): Pair<Boolean, AppState> {
        val auth = s.auth ?: return false to s
        if (lockRemainingMs(s, now) > 0) return false to s
        return if (checkPin(auth, pin)) {
            true to s.copy(pinGuard = PinGuard())
        } else {
            val f = s.pinGuard.failures + 1
            val guard = if (f >= PIN_MAX_FAILURES) PinGuard(0, now.toEpochMilli() + PIN_LOCK_MS) else PinGuard(f, 0)
            false to s.copy(pinGuard = guard)
        }
    }

    private fun derive(secret: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun constantEquals(a: ByteArray, b: ByteArray) = MessageDigest.isEqual(a, b)
    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
    private fun unb64(s: String) = Base64.getDecoder().decode(s)
}
