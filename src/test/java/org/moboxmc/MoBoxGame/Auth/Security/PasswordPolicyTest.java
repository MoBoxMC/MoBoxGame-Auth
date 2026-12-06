package org.moboxmc.MoBoxGame.Auth.Security;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Auth.Config.PasswordPolicy;

import static org.junit.Assert.assertEquals;

public class PasswordPolicyTest {
    private final PasswordPolicy policy = new PasswordPolicy(6,32,true,true);

    @Test
    public void acceptsStrongConfirmation() {
        assertEquals(PasswordPolicy.ValidationResult.OK,policy.validate("Example123","Player_1","Example123",true));
    }

    @Test
    public void rejectsShortSpaceAndMismatch() {
        assertEquals(PasswordPolicy.ValidationResult.TOO_SHORT,policy.validate("A1b","Player_1","A1b",true));
        assertEquals(PasswordPolicy.ValidationResult.HAS_SPACE,policy.validate("Exam ple1","Player_1","Exam ple1",true));
        assertEquals(PasswordPolicy.ValidationResult.CONFIRM_MISMATCH,policy.validate("Example123","Player_1","Example124",true));
    }

    @Test
    public void rejectsWeakAndUsernamePassword() {
        assertEquals(PasswordPolicy.ValidationResult.WEAK,policy.validate("abcdefgh","Player_1","abcdefgh",true));
        assertEquals(PasswordPolicy.ValidationResult.SAME_AS_USERNAME,policy.validate("Player_1","Player_1","Player_1",true));
    }
}