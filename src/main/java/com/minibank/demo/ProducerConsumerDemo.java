package com.minibank.demo;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicIntegerArray;

public class ProducerConsumerDemo {

    private static final int PRODUCERS = 2;
    private static final int CONSUMERS = 3;
    private static final int PER_PRODUCER = 500;
    private static final int TOTAL = PRODUCERS * PER_PRODUCER;
    private static final Transaction STOP = new Transaction(-1);

    private final BlockingQueue<Transaction> queue = new ArrayBlockingQueue<>(20);
    private final AtomicIntegerArray processingCounts = new AtomicIntegerArray(TOTAL);

    private record Transaction(int id) {
    }

    public static void main(String[] args) throws InterruptedException, ExecutionException, TimeoutException {
        new ProducerConsumerDemo().run();
    }

    private void run() throws InterruptedException, ExecutionException, TimeoutException {
        ExecutorService pool = Executors.newFixedThreadPool(PRODUCERS + CONSUMERS);
        try {
            List<Future<Integer>> consumers = new ArrayList<>();
            for (int i = 0; i < CONSUMERS; i++) {
                consumers.add(pool.submit(this::consume));
            }

            List<Future<Integer>> producers = new ArrayList<>();
            for (int i = 0; i < PRODUCERS; i++) {
                int firstId = i * PER_PRODUCER + 1;
                producers.add(pool.submit(() -> produce(firstId)));
            }

            int produced = 0;
            for (Future<Integer> producer : producers) {
                produced += producer.get(30, TimeUnit.SECONDS);
            }
            System.out.printf("Создано транзакций: %d%n", produced);

            for (int i = 0; i < CONSUMERS; i++) {
                if (!queue.offer(STOP, 30, TimeUnit.SECONDS)) {
                    throw new TimeoutException("Не удалось передать сигнал остановки");
                }
            }

            int processed = 0;
            for (int i = 0; i < consumers.size(); i++) {
                int count = consumers.get(i).get(30, TimeUnit.SECONDS);
                System.out.printf("Потребитель %d обработал: %d%n", i + 1, count);
                processed += count;
            }
            verifyResults(produced, processed);
        } finally {
            pool.shutdownNow();
        }
    }

    private int produce(int firstId) throws InterruptedException {
        int count = 0;
        while (count < PER_PRODUCER) {
            queue.put(new Transaction(firstId + count));
            count++;
        }
        return count;
    }

    private int consume() throws InterruptedException {
        int count = 0;
        while (true) {
            Transaction transaction = queue.take();
            if (transaction == STOP) {
                return count;
            }
            processingCounts.incrementAndGet(transaction.id() - 1);
            count++;
        }
    }

    private void verifyResults(int produced, int processed) {
        int missing = 0;
        int duplicates = 0;
        for (int i = 0; i < TOTAL; i++) {
            int count = processingCounts.get(i);
            if (count == 0) {
                missing++;
            } else {
                duplicates += count - 1;
            }
        }

        System.out.printf("Обработано: %d, пропущено: %d, повторных обработок: %d%n",
                processed, missing, duplicates);
        if (produced != TOTAL || processed != TOTAL || missing != 0 || duplicates != 0) {
            throw new IllegalStateException("Ошибка обработки транзакций");
        }
        System.out.println("Каждая транзакция обработана ровно один раз.");
    }
}

//Результат моего запуска:
//Создано транзакций: 1000
//Потребитель 1 обработал: 67
//Потребитель 2 обработал: 374
//Потребитель 3 обработал: 559
//Обработано: 1000, пропущено: 0, повторных обработок: 0
//Каждая транзакция обработана ровно один раз.
//
//Process finished with exit code 0