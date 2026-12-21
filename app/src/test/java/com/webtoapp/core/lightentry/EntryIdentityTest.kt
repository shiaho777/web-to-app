package com.webtoapp.core.lightentry

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class EntryIdentityTest {
    @Test
    fun callerMustBeAnExactLauncherPackage() {
        val id = EntryIdentity.newId()
        val pkg = EntryIdentity.packageFor(id)
        assertThat(EntryIdentity.projectFor(pkg)).isEqualTo(id)
        for (untrusted in listOf(null, "", "42", id, "com.webtoapp", "bad.$pkg", "$pkg.extra",
            pkg.uppercase(), pkg.dropLast(1), pkg.dropLast(1) + "g")) {
            assertThat(EntryIdentity.projectFor(untrusted)).isNull()
        }
    }
}
