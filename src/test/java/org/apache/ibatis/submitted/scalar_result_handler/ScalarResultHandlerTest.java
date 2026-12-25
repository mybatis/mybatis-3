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
package org.apache.ibatis.submitted.scalar_result_handler;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Type;
import java.sql.ResultSet;
import java.sql.SQLException;

import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.ObjectTypeHandler;
import org.apache.ibatis.type.StringTypeHandler;
import org.junit.jupiter.api.Test;

class ScalarResultHandlerTest {
  interface Mapper {
    @Select("select 'abc' as body from (values (1))")
    @Results(@Result(column = "body", property = "body", typeHandler = Marker.class, jdbcType = JdbcType.VARCHAR))
    String scalar();

    @Select("select 'abc' as body from (values (1))")
    @Results(@Result(column = "body", property = "body", typeHandler = Marker.class, jdbcType = JdbcType.VARCHAR))
    Row bean();

    @Select("select 'abc' as body from (values (1))")
    @Results(@Result(column = "body", property = "body"))
    String mapped();

    @Select("select 'abc' as body from (values (1))")
    String plain();

    @Select("select 'abc' as body from (values (1))")
    @Results(@Result(column = "body", property = "body", jdbcType = JdbcType.VARCHAR))
    String jdbcTypeOnly();
  }

  static class Row {
    public String body;
  }

  public static class Marker extends StringTypeHandler {
    @Override
    public String getNullableResult(ResultSet rs, String columnName) throws SQLException {
      return "mapped:" + rs.getString(columnName);
    }
  }

  @Test
  void scalarResultShouldHonorExplicitHandler() {
    UnpooledDataSource ds = new UnpooledDataSource("org.hsqldb.jdbc.JDBCDriver",
        "jdbc:hsqldb:mem:scalar_result_handler;shutdown=true", "SA", "");
    Configuration config = new Configuration(new Environment("test", new JdbcTransactionFactory(), ds));
    config.getTypeHandlerRegistry().register((Type) Object.class, JdbcType.VARCHAR, new ObjectTypeHandler() {
      @Override
      public Object getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return "object:" + rs.getString(columnName);
      }
    });
    config.addMapper(Mapper.class);
    try (SqlSession session = new SqlSessionFactoryBuilder().build(config).openSession()) {
      Mapper mapper = session.getMapper(Mapper.class);
      assertEquals("abc", mapper.plain());
      assertEquals("abc", mapper.mapped());
      assertEquals("abc", mapper.jdbcTypeOnly());
      assertEquals("mapped:abc", mapper.bean().body);
      assertEquals("mapped:abc", mapper.scalar());
    }
  }
}
