/*
 *    Copyright 2009-2026 the original author or authors.
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *       https://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 */
package org.apache.ibatis.cache.decorators;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.apache.ibatis.cache.impl.PerpetualCache;
import org.junit.jupiter.api.Test;

class TransactionalCacheTest {

  @Test
  void shouldNotCacheEntriesReadBeforeAnotherTransactionClearsTheCache() {
    PerpetualCache cache = new PerpetualCache("test");
    TransactionalCache reader = new TransactionalCache(cache);
    TransactionalCache writer = new TransactionalCache(cache);
    TransactionalCache freshWriter = new TransactionalCache(cache);

    assertNull(reader.getObject("key"));
    reader.putObject("key", "stale");
    writer.clear();
    writer.commit();
    assertNull(freshWriter.getObject("key"));
    freshWriter.putObject("key", "fresh");
    freshWriter.commit();
    reader.commit();

    assertEquals("fresh", cache.getObject("key"));
  }

  @Test
  void shouldReleaseBlockingCacheLockWhenDiscardingAnEntry() {
    BlockingCache cache = new BlockingCache(new PerpetualCache("test"));
    cache.setTimeout(100);
    TransactionalCache reader = new TransactionalCache(cache);
    TransactionalCache writer = new TransactionalCache(cache);

    assertNull(reader.getObject("key"));
    reader.putObject("key", "stale");
    writer.clear();
    writer.commit();
    reader.commit();

    assertNull(cache.getObject("key"));
    cache.removeObject("key");
  }

  @Test
  void shouldCacheEntriesReadAfterItsOwnClear() {
    PerpetualCache cache = new PerpetualCache("test");
    TransactionalCache transaction = new TransactionalCache(cache);

    assertNull(transaction.getObject("key"));
    transaction.putObject("key", "old");
    transaction.clear();
    assertNull(transaction.getObject("key"));
    transaction.putObject("key", "fresh");
    transaction.commit();

    assertEquals("fresh", cache.getObject("key"));
  }

  @Test
  void shouldDiscardResultIfCacheIsClearedDuringQueryAfterLocalClear() {
    PerpetualCache cache = new PerpetualCache("test");
    TransactionalCache reader = new TransactionalCache(cache);
    TransactionalCache writer = new TransactionalCache(cache);

    reader.clear();
    assertNull(reader.getObject("key"));
    // Another transaction commits between the cache miss and buffering the query result.
    writer.clear();
    writer.commit();
    reader.putObject("key", "stale");
    reader.commit();

    assertNull(cache.getObject("key"));
  }

  @Test
  void shouldNotRefreshReadGenerationOnRepeatedMissAfterLocalClear() {
    PerpetualCache cache = new PerpetualCache("test");
    TransactionalCache reader = new TransactionalCache(cache);
    TransactionalCache writer = new TransactionalCache(cache);

    reader.clear();
    assertNull(reader.getObject("key"));
    reader.putObject("key", "stale");
    writer.clear();
    writer.commit();
    // The session-local cache can still supply the first result on a second query.
    assertNull(reader.getObject("key"));
    reader.putObject("key", "stale");
    reader.commit();

    assertNull(cache.getObject("key"));
  }
}
