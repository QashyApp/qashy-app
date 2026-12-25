package com.qashyapp.qashy.lock

import com.lambdapioneer.argon2kt.Argon2Kt
import com.lambdapioneer.argon2kt.Argon2Mode

class Argon2Hasher : PasswordHasher {
    private val argon2 by lazy { Argon2Kt() }

    override fun hash(password: ByteArray, salt: ByteArray, cost: HashCost): ByteArray =
        argon2.hash(
            mode = Argon2Mode.ARGON2_ID,
            password = password,
            salt = salt,
            tCostInIterations = cost.passes,
            mCostInKibibyte = cost.memoryKib,
            parallelism = cost.lanes,
            hashLengthInBytes = 32,
        ).rawHashAsByteArray()
}
