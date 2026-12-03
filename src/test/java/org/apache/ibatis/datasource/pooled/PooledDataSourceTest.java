/*
 *    Copyright 2009-2023 the original author or authors.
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
package org.apache.ibatis.datasource.pooled;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class PooledDataSourceTest {

  PooledDataSource dataSource;

  @BeforeEach
  void beforeEach() {
    dataSource = new PooledDataSource("org.hsqldb.jdbcDriver", "jdbc:hsqldb:mem:multipledrivers", "sa", "");
  }

  @Test
  void shouldBlockUntilConnectionIsAvailableInPooledDataSource() throws Exception {
    dataSource.setPoolMaximumCheckoutTime(20000);

    List<Connection> connections = new ArrayList<>();
    CountDownLatch latch = new CountDownLatch(1);

    for (int i = 0; i < dataSource.getPoolMaximumActiveConnections(); i++) {
      connections.add(dataSource.getConnection());
    }

    new Thread(() -> {
      try {
        dataSource.getConnection();
        latch.countDown();
      } catch (Exception e) {
        throw new RuntimeException(e);
      }
    }).start();

    assertFalse(latch.await(1000, TimeUnit.MILLISECONDS));
    connections.get(0).close();
    assertTrue(latch.await(1000, TimeUnit.MILLISECONDS));
  }

  @Test
  void PoppedConnectionShouldBeNotEqualToClosedConnection() throws Exception {
    Connection connectionToClose = dataSource.getConnection();
    CountDownLatch latch = new CountDownLatch(1);

    new Thread(() -> {
      try {
        latch.await();
        assertNotEquals(connectionToClose, dataSource.getConnection());
      } catch (Exception e) {
        throw new RuntimeException(e);
      }
    }).start();

    connectionToClose.close();
    latch.countDown();
  }

  @Test
  void shouldEnsureCorrectIdleConnectionCount() throws Exception {
    dataSource.setPoolMaximumActiveConnections(10);
    dataSource.setPoolMaximumIdleConnections(5);

    PoolState poolState = dataSource.getPoolState();
    List<Connection> connections = new ArrayList<>();

    for (int i = 0; i < dataSource.getPoolMaximumActiveConnections(); i++) {
      connections.add(dataSource.getConnection());
    }

    assertEquals(0, poolState.getIdleConnectionCount());

    for (int i = 0; i < dataSource.getPoolMaximumActiveConnections(); i++) {
      connections.get(i).close();
    }

    assertEquals(dataSource.getPoolMaximumIdleConnections(), poolState.getIdleConnectionCount());

    for (int i = 0; i < dataSource.getPoolMaximumIdleConnections(); i++) {
      dataSource.getConnection();
    }

    assertEquals(0, poolState.getIdleConnectionCount());
  }

  @Test
  void connectionShouldBeAvailableAfterMaximumCheckoutTime() throws Exception {
    dataSource.setPoolMaximumCheckoutTime(1000);
    dataSource.setPoolTimeToWait(500);

    int poolMaximumActiveConnections = dataSource.getPoolMaximumActiveConnections();
    CountDownLatch latch = new CountDownLatch(1);

    for (int i = 0; i < poolMaximumActiveConnections; i++) {
      dataSource.getConnection();
    }

    new Thread(() -> {
      try {
        dataSource.getConnection();
        latch.countDown();
      } catch (Exception e) {
        throw new RuntimeException(e);
      }
    }).start();

    assertTrue(latch.await(5000, TimeUnit.MILLISECONDS));
  }

  @Test
  void forceCloseAllShouldRemoveAllActiveAndIdleConnection() throws SQLException {
    dataSource.setPoolMaximumActiveConnections(10);
    dataSource.setPoolMaximumIdleConnections(5);

    PoolState poolState = dataSource.getPoolState();
    List<Connection> connections = new ArrayList<>();

    for (int i = 0; i < dataSource.getPoolMaximumActiveConnections(); i++) {
      connections.add(dataSource.getConnection());
    }

    for (int i = 0; i < dataSource.getPoolMaximumIdleConnections(); i++) {
      connections.get(i).close();
    }

    assertEquals(dataSource.getPoolMaximumActiveConnections() - poolState.getIdleConnectionCount(),
        poolState.getActiveConnectionCount());
    assertEquals(dataSource.getPoolMaximumIdleConnections(), poolState.getIdleConnectionCount());

    dataSource.forceCloseAll();

    assertEquals(0, poolState.getActiveConnectionCount());
    assertEquals(0, poolState.getIdleConnectionCount());
  }

  @Test
  void forceCloseAllShouldAttemptPhysicalCloseEvenIfReadingAutoCommitOrRollbackFails() throws SQLException {
    UnpooledDataSource underlying = mock(UnpooledDataSource.class);
    Connection healthy = mock(Connection.class);
    Connection active = mock(Connection.class);
    Connection idle = mock(Connection.class);
    when(underlying.getConnection()).thenReturn(healthy, active, idle);
    when(healthy.getAutoCommit()).thenReturn(true);
    when(active.getAutoCommit()).thenReturn(true);
    when(idle.getAutoCommit()).thenReturn(true);
    PooledDataSource pool = new PooledDataSource(underlying);
    pool.forceCloseAll();
    pool.getConnection();
    pool.getConnection();
    pool.getConnection().close();
    assertEquals(2, pool.getPoolState().getActiveConnectionCount());
    assertEquals(1, pool.getPoolState().getIdleConnectionCount());

    when(healthy.getAutoCommit()).thenReturn(false);
    when(active.getAutoCommit()).thenThrow(new SQLException("Cannot read auto-commit"));
    when(idle.getAutoCommit()).thenReturn(false);
    doThrow(new SQLException("Cannot roll back")).when(idle).rollback();

    pool.forceCloseAll();

    InOrder healthyCleanup = inOrder(healthy);
    healthyCleanup.verify(healthy).rollback();
    healthyCleanup.verify(healthy).close();
    verify(idle).rollback();
    assertAll(() -> verify(active).close(), () -> verify(idle).close(),
        () -> assertEquals(0, pool.getPoolState().getActiveConnectionCount()),
        () -> assertEquals(0, pool.getPoolState().getIdleConnectionCount()));
  }
}
