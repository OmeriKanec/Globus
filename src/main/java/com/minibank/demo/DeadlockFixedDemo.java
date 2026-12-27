package com.minibank.demo;

import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

public class DeadlockFixedDemo {

    private static final long TIMEOUT_MS = 30000;

    private final CountDownLatch ready = new CountDownLatch(2);
    private final CountDownLatch finished = new CountDownLatch(2);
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
        System.out.println("После исправления. Первым блокируем счёт с меньшим id.");
        new DeadlockFixedDemo().run();
    }

    private void run() throws InterruptedException {
        Account a = new Account(1);
        Account b = new Account(2);

        Thread forward = Thread.ofPlatform().name("A -> B")
                .start(() -> transfer(a, b, new BigDecimal("100.00")));
        Thread reverse = Thread.ofPlatform().name("B -> A")
                .start(() -> transfer(b, a, new BigDecimal("50.00")));

        try {
            if (!finished.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                throw new IllegalStateException("Переводы не завершились за отведённое время");
            }
            if (a.balance.compareTo(new BigDecimal("950.00")) != 0
                    || b.balance.compareTo(new BigDecimal("1050.00")) != 0) {
                throw new IllegalStateException("Неверные балансы после переводов");
            }
            System.out.println("Оба перевода выполнены без дедлока.");
        } finally {
            cancelled = true;
            forward.interrupt();
            reverse.interrupt();
            forward.join();
            reverse.join();
        }

        System.out.printf("Итоговые балансы: A = %s, B = %s%n", a.balance, b.balance);
    }

    private void transfer(Account from, Account to, BigDecimal amount) {
        Account first = from.id > to.id ? to : from;
        Account second = from.id > to.id ? from : to;

        String name = Thread.currentThread().getName();
        try {
            ready.countDown();
            ready.await();

            first.lock.lockInterruptibly();
            try {
                System.out.printf("%s захватил счёт %d%n", name, first.id);
                System.out.printf("%s ожидает счёт %d%n", name, second.id);
                second.lock.lockInterruptibly();
                try {
                    System.out.printf("%s захватил счёт %d%n", name, second.id);
                    if (!cancelled) {
                        from.balance = from.balance.subtract(amount);
                        to.balance = to.balance.add(amount);
                    }
                } finally {
                    second.lock.unlock();
                }
            } finally {
                first.lock.unlock();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            finished.countDown();
        }
    }
}
