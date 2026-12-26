package com.example.ps_inspection

import com.example.ps_inspection.data.utils.InputValidator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InputValidatorTest {

    @Test
    fun acceptsBothDecimalSeparatorsInsideRange() {
        assertTrue(InputValidator.isInRange("0,8", 0.7, 0.9))
        assertTrue(InputValidator.isInRange("0.8", 0.7, 0.9))
        assertTrue(InputValidator.isInRange("-10,5", -60.0, 40.0))
    }

    @Test
    fun rejectsOutOfRangeAndNonNumericInput() {
        assertFalse(InputValidator.isInRange("1,2", 0.7, 0.9))
        assertFalse(InputValidator.isInRange("abc", -60.0, 40.0))
    }

    @Test
    fun blankFieldIsNotAnError() {
        assertTrue(InputValidator.isInRange("", 0.7, 0.9))
        assertTrue(InputValidator.isInRange("   ", 0.7, 0.9))
    }
}
