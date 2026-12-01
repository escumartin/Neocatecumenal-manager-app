package io.github.escumartin.neocatecumenal.groups.application;

import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;

class CountingTransactions implements TransactionOperations {

    int executions;

    @Override
    public <T> T execute(TransactionCallback<T> action) throws TransactionException {
        executions++;
        return action.doInTransaction(null);
    }
}
