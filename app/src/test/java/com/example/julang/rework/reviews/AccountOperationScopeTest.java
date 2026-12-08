package com.example.julang.rework.reviews;
import com.example.julang.rework.core.contracts.AppResult;
import java.util.concurrent.atomic.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class AccountOperationScopeTest {
    @Test public void queuedWriteNeverRunsUnderReplacementAccount() {
        AtomicReference<String> account=new AtomicReference<>("user_a");AccountOperationScope s=new AccountOperationScope(account::get);AtomicBoolean sent=new AtomicBoolean();
        account.set("user_b");assertEquals(AppResult.State.CANCELED,s.run("user_a",()->{sent.set(true);return AppResult.success(true);}).getState());assertFalse(sent.get());
        assertTrue(s.matches());
    }
    @Test public void transportCanDetectSwitchInsideOperationAndScopeIsRemoved() {
        AtomicReference<String> account=new AtomicReference<>("user_a");AccountOperationScope s=new AccountOperationScope(account::get);
        s.run("user_a",()->{account.set("user_b");assertFalse(s.matches());return AppResult.canceled();});assertTrue(s.matches());
    }
}
