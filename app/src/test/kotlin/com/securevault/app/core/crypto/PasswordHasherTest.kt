package com.securevault.app.core.crypto

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PasswordHasherTest {

    private val hasher = PasswordHasher()

    @Test
    fun `correct PIN verifies successfully`() {
        val result = hasher.hash("123456".toCharArray())
        assertThat(hasher.verify("123456".toCharArray(), result.hash, result.salt)).isTrue()
    }

    @Test
    fun `incorrect PIN fails verification`() {
        val result = hasher.hash("123456".toCharArray())
        assertThat(hasher.verify("654321".toCharArray(), result.hash, result.salt)).isFalse()
    }

    @Test
    fun `same PIN hashed twice produces different hashes due to random salt`() {
        val result1 = hasher.hash("000000".toCharArray())
        val result2 = hasher.hash("000000".toCharArray())
        assertThat(result1.hash).isNotEqualTo(result2.hash)
        assertThat(result1.salt).isNotEqualTo(result2.salt)
    }

    @Test
    fun `empty pin still hashes without throwing`() {
        val result = hasher.hash("".toCharArray())
        assertThat(hasher.verify("".toCharArray(), result.hash, result.salt)).isTrue()
    }
}
