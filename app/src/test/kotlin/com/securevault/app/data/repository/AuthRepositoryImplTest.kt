package com.securevault.app.data.repository

import com.google.common.truth.Truth.assertThat
import com.securevault.app.core.crypto.PasswordHasher
import com.securevault.app.data.local.datastore.AuthDataStore
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class AuthRepositoryImplTest {

    private lateinit var authDataStore: AuthDataStore
    private lateinit var passwordHasher: PasswordHasher
    private lateinit var repository: AuthRepositoryImpl

    @Before
    fun setUp() {
        authDataStore = mockk(relaxed = true)
        passwordHasher = PasswordHasher() // real implementation — cheap, deterministic given fixed inputs
        repository = AuthRepositoryImpl(authDataStore, passwordHasher)
    }

    @Test
    fun `correct real pin succeeds and resets failed attempts`() = runTest {
        val hashed = passwordHasher.hash("123456".toCharArray())
        coEvery { authDataStore.getLockoutUntil() } returns 0L
        coEvery { authDataStore.getRealCredential() } returns (hashed.hash to hashed.salt)
        coEvery { authDataStore.getDecoyCredential() } returns null

        val result = repository.verifyPin("123456")

        assertThat(result.success).isTrue()
        coVerify { authDataStore.resetFailedAttempts() }
    }

    @Test
    fun `wrong pin increments failed attempts and reports remaining tries`() = runTest {
        val hashed = passwordHasher.hash("123456".toCharArray())
        coEvery { authDataStore.getLockoutUntil() } returns 0L
        coEvery { authDataStore.getRealCredential() } returns (hashed.hash to hashed.salt)
        coEvery { authDataStore.getDecoyCredential() } returns null
        coEvery { authDataStore.incrementFailedAttempts() } returns 2

        val result = repository.verifyPin("000000")

        assertThat(result.success).isFalse()
        assertThat(result.remainingAttempts).isEqualTo(3) // 5 max - 2 attempts
    }

    @Test
    fun `fifth consecutive failure triggers lockout`() = runTest {
        val hashed = passwordHasher.hash("123456".toCharArray())
        coEvery { authDataStore.getLockoutUntil() } returns 0L
        coEvery { authDataStore.getRealCredential() } returns (hashed.hash to hashed.salt)
        coEvery { authDataStore.getDecoyCredential() } returns null
        coEvery { authDataStore.incrementFailedAttempts() } returns 5

        val result = repository.verifyPin("000000")

        assertThat(result.remainingAttempts).isEqualTo(0)
        assertThat(result.lockedOutForSeconds).isEqualTo(30) // base tier lockout
        coVerify { authDataStore.setLockoutUntil(any()) }
    }

    @Test
    fun `decoy pin unlocks decoy vault mode when it differs from real pin`() = runTest {
        val realHashed = passwordHasher.hash("111111".toCharArray())
        val decoyHashed = passwordHasher.hash("222222".toCharArray())
        coEvery { authDataStore.getLockoutUntil() } returns 0L
        coEvery { authDataStore.getRealCredential() } returns (realHashed.hash to realHashed.salt)
        coEvery { authDataStore.getDecoyCredential() } returns (decoyHashed.hash to decoyHashed.salt)

        val result = repository.verifyPin("222222")

        assertThat(result.success).isTrue()
        assertThat(result.vaultMode?.name).isEqualTo("DECOY")
    }

    @Test
    fun `active lockout rejects attempts immediately without checking pin`() = runTest {
        coEvery { authDataStore.getLockoutUntil() } returns System.currentTimeMillis() + 15_000

        val result = repository.verifyPin("123456")

        assertThat(result.success).isFalse()
        assertThat(result.lockedOutForSeconds).isAtLeast(1)
        coVerify(exactly = 0) { authDataStore.getRealCredential() }
    }
}
