package com.bahikhata.app

import com.bahikhata.app.core.util.UpiHelper
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpiHelperTest {

    @Test
    fun `accepts well-formed upi ids`() {
        assertTrue(UpiHelper.isValidUpiId("shop@okhdfc"))
        assertTrue(UpiHelper.isValidUpiId("ram.kumar-123@upi"))
        assertTrue(UpiHelper.isValidUpiId("  abc@ybl  "))
    }

    @Test
    fun `rejects malformed upi ids`() {
        assertFalse(UpiHelper.isValidUpiId(""))
        assertFalse(UpiHelper.isValidUpiId("noatsign"))
        assertFalse(UpiHelper.isValidUpiId("@upi"))
        assertFalse(UpiHelper.isValidUpiId("a@upi"))
        assertFalse(UpiHelper.isValidUpiId("shop@"))
        assertFalse(UpiHelper.isValidUpiId("shop @upi"))
    }

}
