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
package org.apache.ibatis.reflection.wrapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Array;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.SelectKey;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.junit.jupiter.api.Test;

class MapWrapperIndexedPropertyTest {

  @Test
  void recognizesNestedPropertyOfIndexedMapValue() {
    MetaObject metaObject = SystemMetaObject.forObject(Map.of("items", List.of(Map.of("id", 42))));

    assertEquals(42, metaObject.getValue("items[0].id"));
    assertTrue(metaObject.hasGetter("items[0].id"));
    assertFalse(metaObject.hasGetter("items[0].missing"));
    assertFalse(metaObject.hasGetter("missing[0].id"));
    MetaObject keyed = SystemMetaObject.forObject(Map.of("items", Map.of("first", Map.of("id", 42))));
    assertTrue(keyed.hasGetter("items[first].id"));
    assertTrue(keyed.hasGetter("items.first.id"));
  }

  @Test
  void selectKeyReadsNestedPropertyFromMapResult() throws Exception {
    UnpooledDataSource dataSource = new UnpooledDataSource("org.h2.Driver",
        "jdbc:h2:mem:indexed_select_key;DB_CLOSE_DELAY=-1", "sa", "");
    try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
      statement.execute("CREATE TABLE IF NOT EXISTS key_test (id INTEGER)");
    }
    Configuration configuration = new Configuration(new Environment("test", new JdbcTransactionFactory(), dataSource));
    configuration.getTypeHandlerRegistry().register(Object.class, JdbcType.ARRAY, new ItemsTypeHandler());
    configuration.addMapper(IndexedKeyMapper.class);
    SqlSessionFactory factory = new SqlSessionFactoryBuilder().build(configuration);
    Map<String, Object> item = new HashMap<>();
    Map<String, Object> parameter = Map.of("items", List.of(item));
    try (SqlSession session = factory.openSession()) {
      assertEquals(1, session.getMapper(IndexedKeyMapper.class).insert(parameter));
    }
    assertEquals(42, item.get("id"));
  }

  interface IndexedKeyMapper {
    @Insert("INSERT INTO key_test(id) VALUES(#{items[0].id})")
    @SelectKey(statement = "SELECT ARRAY[42] AS \"items\"", keyProperty = "items[0].id", before = true, resultType = Map.class)
    int insert(Map<String, Object> parameter);
  }

  static class ItemsTypeHandler extends BaseTypeHandler<Object> {
    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, Object value, JdbcType jdbcType) throws SQLException {
      throw new UnsupportedOperationException();
    }

    @Override
    public Object getNullableResult(ResultSet rs, String name) throws SQLException {
      return items(rs.getArray(name));
    }

    @Override
    public Object getNullableResult(ResultSet rs, int index) throws SQLException {
      return items(rs.getArray(index));
    }

    @Override
    public Object getNullableResult(CallableStatement cs, int index) throws SQLException {
      return items(cs.getArray(index));
    }

    private Object items(Array array) throws SQLException {
      try {
        Object[] values = (Object[]) array.getArray();
        return List.of(Map.of("id", values[0]));
      } finally {
        array.free();
      }
    }
  }
}
