package com.example.julang.rework.reviews;
import com.example.julang.rework.core.contracts.*;
import java.util.function.Supplier;

/** Binds queued work to its initiating account, including a switch before transport starts. */
public final class AccountOperationScope {
    private final Supplier<String> current;
    private final ThreadLocal<String> expected=new ThreadLocal<>();
    public AccountOperationScope(Supplier<String> current) {this.current=current;}
    public boolean matches() {return expected.get()==null||expected.get().equals(current.get());}
    public <T> AppResult<T> run(String account,Supplier<AppResult<T>> operation) {
        ContractIds.requireValidId("account",account);String previous=expected.get();expected.set(account);
        try {return matches()?operation.get():AppResult.canceled();}
        finally {if(previous==null)expected.remove();else expected.set(previous);}
    }
}
