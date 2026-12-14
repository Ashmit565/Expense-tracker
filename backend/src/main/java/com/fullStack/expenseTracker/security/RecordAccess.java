package com.fullStack.expenseTracker.security;

import com.fullStack.expenseTracker.repository.SavedTransactionRepository;
import com.fullStack.expenseTracker.repository.TransactionRepository;
import org.springframework.stereotype.Component;

@Component
public class RecordAccess {
    private final TransactionRepository transactions;
    private final SavedTransactionRepository savedTransactions;

    public RecordAccess(TransactionRepository transactions, SavedTransactionRepository savedTransactions) {
        this.transactions = transactions;
        this.savedTransactions = savedTransactions;
    }

    public boolean ownsTransaction(Long id, long userId) {
        return id != null && transactions.existsByTransactionIdAndUser_Id(id, userId);
    }

    public boolean ownsSavedTransaction(long id, long userId) {
        return savedTransactions.existsByPlanIdAndUserId(id, userId);
    }
}
