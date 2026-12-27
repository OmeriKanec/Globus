package com.minibank.demo;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.locks.ReentrantLock;

public class DeadlockDemo {

    private static final long TIMEOUT_MS = 30000;

    private final CountDownLatch firstLocks = new CountDownLatch(2);
    private volatile boolean cancelled;

    private static class Account {
        private final long id;
        private final ReentrantLock lock = new ReentrantLock();
        private BigDecimal balance = new BigDecimal("1000.00");

        private Account(long id) {
            this.id = id;
        }
    }

    public static void main(String[] args) throws InterruptedException {
        System.out.println("До исправления. Первым блокируем счёт отправителя.");
        new DeadlockDemo().run();
    }

    private void run() throws InterruptedException {
        Account a = new Account(1);
        Account b = new Account(2);

        Thread forward = Thread.ofPlatform().name("A -> B")
                .start(() -> transfer(a, b, new BigDecimal("100.00")));
        Thread reverse = Thread.ofPlatform().name("B -> A")
                .start(() -> transfer(b, a, new BigDecimal("50.00")));

        try {
            forward.join(TIMEOUT_MS);
            confirmDeadlock(forward, reverse);
            System.out.println("Обнаружен дедлок. Прерываем оба перевода.");
        } finally {
            cancelled = true;
            forward.interrupt();
            reverse.interrupt();
            forward.join();
            reverse.join();
        }

        System.out.printf("Итоговые балансы: A = %s, B = %s%n", a.balance, b.balance);
    }

    private void confirmDeadlock(Thread forward, Thread reverse) {
        ThreadInfo[] threads = ManagementFactory.getThreadMXBean()
                .getThreadInfo(new long[]{forward.threadId(), reverse.threadId()});

        if (threads[0] == null || threads[1] == null
                || threads[0].getLockOwnerId() != reverse.threadId()
                || threads[1].getLockOwnerId() != forward.threadId()) {
            throw new IllegalStateException("Дедлок не подтверждён");
        }
    }

    private void transfer(Account from, Account to, BigDecimal amount) {
        String name = Thread.currentThread().getName();
        try {
            from.lock.lockInterruptibly();
            try {
                System.out.printf("%s захватил счёт %d%n", name, from.id);
                firstLocks.countDown();
                firstLocks.await();

                System.out.printf("%s ожидает счёт %d%n", name, to.id);
                to.lock.lockInterruptibly();
                try {
                    System.out.printf("%s захватил счёт %d%n", name, to.id);
                    if (!cancelled) {
                        from.balance = from.balance.subtract(amount);
                        to.balance = to.balance.add(amount);
                    }
                } finally {
                    to.lock.unlock();
                }
            } finally {
                from.lock.unlock();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
