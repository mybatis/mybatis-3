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
package org.apache.ibatis.datasource.unpooled;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Enumeration;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

class UnpooledDataSourceTest {

  @Test
  void shouldCloseConnectionWhenConfigurationFails() throws Exception {
    String url = "jdbc:h2:mem:failedConnectionSetup";
    UnpooledDataSource dataSource = new UnpooledDataSource("org.h2.Driver", url, "sa", "");
    try (Connection observer = dataSource.getConnection(); Statement statement = observer.createStatement()) {
      dataSource.setDefaultTransactionIsolationLevel(-1);
      assertThrows(SQLException.class, dataSource::getConnection);
      try (ResultSet sessions = statement.executeQuery("select count(*) from information_schema.sessions")) {
        sessions.next();
        assertEquals(1, sessions.getInt(1));
      }
    }
  }

  @Test
  void shouldPreserveConfigurationFailureWhenCloseFails() throws Exception {
    String url = "jdbc:mybatis:failedClose";
    Driver driver = mock(Driver.class);
    Connection connection = mock(Connection.class);
    SQLException setupFailure = new SQLException("setup");
    SQLException closeFailure = new SQLException("close");
    when(driver.connect(eq(url), any())).thenReturn(connection);
    doThrow(setupFailure).when(connection).setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
    doThrow(closeFailure).when(connection).close();
    UnpooledDataSource dataSource = new UnpooledDataSource("org.h2.Driver", url, null, null);
    dataSource.setDefaultTransactionIsolationLevel(Connection.TRANSACTION_SERIALIZABLE);
    DriverManager.registerDriver(driver);
    try {
      assertSame(setupFailure, assertThrows(SQLException.class, dataSource::getConnection));
      assertArrayEquals(new Throwable[] { closeFailure }, setupFailure.getSuppressed());
    } finally {
      DriverManager.deregisterDriver(driver);
    }
  }

  @Test
  void shouldNotRegisterTheSameDriverMultipleTimes() throws Exception {
    // https://github.com/mybatis/old-google-code-issues/issues/430
    UnpooledDataSource dataSource = new UnpooledDataSource("org.hsqldb.jdbcDriver", "jdbc:hsqldb:mem:multipledrivers",
        "sa", "");
    dataSource.getConnection().close();
    int before = countRegisteredDrivers();
    dataSource = new UnpooledDataSource("org.hsqldb.jdbcDriver", "jdbc:hsqldb:mem:multipledrivers", "sa", "");
    dataSource.getConnection().close();
    assertEquals(before, countRegisteredDrivers());
  }

  @Disabled("Requires MySQL server and a driver.")
  @Test
  void shouldRegisterDynamicallyLoadedDriver() throws Exception {
    int before = countRegisteredDrivers();
    ClassLoader driverClassLoader = new URLClassLoader(
        new URL[] { URI.create("jar:file:/PATH_TO/mysql-connector-java-5.1.25.jar!/").toURL() });
    UnpooledDataSource dataSource = new UnpooledDataSource(driverClassLoader, "com.mysql.jdbc.Driver",
        "jdbc:mysql://127.0.0.1/test", "root", "");
    dataSource.getConnection().close();
    assertEquals(before + 1, countRegisteredDrivers());
    driverClassLoader = new URLClassLoader(
        new URL[] { URI.create("jar:file:/PATH_TO/mysql-connector-java-5.1.25.jar!/").toURL() });
    dataSource = new UnpooledDataSource(driverClassLoader, "com.mysql.jdbc.Driver", "jdbc:mysql://127.0.0.1/test",
        "root", "");
    dataSource.getConnection().close();
    assertEquals(before + 1, countRegisteredDrivers());
  }

  int countRegisteredDrivers() {
    Enumeration<Driver> drivers = DriverManager.getDrivers();
    int count = 0;
    while (drivers.hasMoreElements()) {
      drivers.nextElement();
      count++;
    }
    return count;
  }

}
