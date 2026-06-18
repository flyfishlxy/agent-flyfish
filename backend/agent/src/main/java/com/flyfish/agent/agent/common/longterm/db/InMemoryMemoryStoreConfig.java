package com.flyfish.agent.agent.common.longterm.db;

import com.flyfish.agent.agent.common.longterm.core.MemoryGenerationResult;
import com.flyfish.agent.agent.common.longterm.model.MemoryRecordContext;
import com.flyfish.agent.agent.common.longterm.model.MemoryScopeKey;
import com.flyfish.agent.agent.common.longterm.spi.DailyMemoryStore;
import com.flyfish.agent.agent.common.longterm.spi.DailyMemoryView;
import com.flyfish.agent.agent.common.longterm.spi.LongTermMemoryStore;
import com.flyfish.agent.agent.common.longterm.spi.LongTermMemoryView;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 基于内存的记忆存储实现（MVP 阶段）。
 * 后续接入业务时可替换为 MyBatis 持久化实现。
 *
 * 
 * @since 2026-05-20
 */
@Slf4j
@Configuration
public class InMemoryMemoryStoreConfig {

    @Bean
    public DailyMemoryStore dailyMemoryStore() {
        return new InMemoryDailyMemoryStore();
    }

    @Bean
    public LongTermMemoryStore longTermMemoryStore() {
        return new InMemoryLongTermMemoryStore();
    }

    /**
     * 基于内存的 DailyMemoryStore
     */
    static class InMemoryDailyMemoryStore implements DailyMemoryStore {
        private final ConcurrentHashMap<String, DailyMemoryView> store = new ConcurrentHashMap<>();
        private final AtomicLong sequence = new AtomicLong(0);

        @Override
        public boolean save(MemoryRecordContext context, MemoryGenerationResult result) {
            long id = sequence.incrementAndGet();
            store.put(context.getSessionId() + ":" + id,
                    DailyMemoryView.builder()
                            .sequenceId(id)
                            .content(result.text())
                            .build());
            return true;
        }

        @Override
        public List<DailyMemoryView> findRecent(MemoryScopeKey scopeKey, int limit) {
            return List.of();
        }

        @Override
        public List<DailyMemoryView> findAfterId(MemoryScopeKey scopeKey, long afterId, int limit) {
            return List.of();
        }
    }

    /**
     * 基于内存的 LongTermMemoryStore
     */
    static class InMemoryLongTermMemoryStore implements LongTermMemoryStore {
        private final ConcurrentHashMap<String, LongTermMemoryView> store = new ConcurrentHashMap<>();

        @Override
        public Optional<LongTermMemoryView> findByScope(MemoryScopeKey scopeKey) {
            return Optional.ofNullable(store.get(scopeKey.toString()));
        }

        @Override
        public boolean create(MemoryScopeKey scopeKey, MemoryGenerationResult result, long maxDailyMemoryId) {
            store.put(scopeKey.toString(),
                    LongTermMemoryView.builder()
                            .content(result.text())
                            .maxDailyMemoryId(maxDailyMemoryId)
                            .version(1L)
                            .modifiedAt(java.time.Instant.now())
                            .build());
            return true;
        }

        @Override
        public boolean updateConsolidated(MemoryScopeKey scopeKey, long expectedVersion,
                                          MemoryGenerationResult result, long maxDailyMemoryId) {
            LongTermMemoryView existing = store.get(scopeKey.toString());
            if (existing != null && existing.getVersion() == expectedVersion) {
                store.put(scopeKey.toString(),
                        LongTermMemoryView.builder()
                                .content(result.text())
                                .maxDailyMemoryId(maxDailyMemoryId)
                                .version(expectedVersion + 1)
                                .modifiedAt(java.time.Instant.now())
                                .build());
                return true;
            }
            return false;
        }
    }
}
