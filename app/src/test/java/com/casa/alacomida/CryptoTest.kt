package com.casa.alacomida

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CryptoTest {
    private val code = "alacomida-k3m9x2p7qr8tfz"

    @Test fun roundTrip() {
        val k = Crypto.key(code)
        val sealed = Crypto.sealText(k, """{"t":"call","name":"Mamá"}""")
        assertEquals("""{"t":"call","name":"Mamá"}""", Crypto.openText(k, sealed))
    }

    @Test fun otherHouseCannotRead() {
        val sealed = Crypto.sealText(Crypto.key(code), "hola")
        assertNull(Crypto.openText(Crypto.key("otra-casa-123456"), sealed))
        assertNull(Crypto.openText(Crypto.key(code), "texto plano"))
    }

    @Test fun topicHidesCode() {
        val t = Crypto.topic(code)
        assertNotEquals(code, t)
        assertEquals(t, Crypto.topic(code))
        assert(!t.contains("k3m9"))
    }

    @Test fun parseInvites() {
        assertEquals(Invite.Data(code, null), Invite.parse("acomer://unirse?c=$code"))
        assertEquals(Invite.Data(code, "https://ntfy.mi-casa.com"), Invite.parse(Invite.link(code, "https://ntfy.mi-casa.com")))
        assertEquals(Invite.Data(code, null), Invite.parse("  $code  "))
        assertNull(Invite.parse("hola"))
        assertNull(Invite.parse("acomer://unirse?c=$code&s=http://inseguro.com")?.server)
    }
}
