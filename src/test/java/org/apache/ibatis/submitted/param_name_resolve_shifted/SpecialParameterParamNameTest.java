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
package org.apache.ibatis.submitted.param_name_resolve_shifted;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.Reader;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.jdbc.ScriptRunner;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.TypeHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Tests that parameter types are resolved from the actual parameter position when a special parameter
 * ({@link RowBounds} or {@code ResultHandler}) precedes the regular parameters.
 */
class SpecialParameterParamNameTest {

  private static SqlSessionFactory sqlSessionFactory;

  @BeforeAll
  static void setUp() throws Exception {
    // create an SqlSessionFactory
    try (Reader reader = Resources
        .getResourceAsReader("org/apache/ibatis/submitted/param_name_resolve_shifted/mybatis-config.xml")) {
      sqlSessionFactory = new SqlSessionFactoryBuilder().build(reader);
    }
    // the type handlers must be registered before the mapper is parsed
    sqlSessionFactory.getConfiguration().getTypeHandlerRegistry().register(Foo.class, new FooTypeHandler());
    sqlSessionFactory.getConfiguration().getTypeHandlerRegistry().register(List.class, new ListTypeHandler());
    sqlSessionFactory.getConfiguration().addMapper(Mapper.class);

    // populate in-memory database
    try (Connection conn = sqlSessionFactory.getConfiguration().getEnvironment().getDataSource().getConnection();
        Reader reader = Resources
            .getResourceAsReader("org/apache/ibatis/submitted/param_name_resolve_shifted/CreateDB.sql")) {
      ScriptRunner runner = new ScriptRunner(conn);
      runner.setLogWriter(null);
      runner.runScript(reader);
    }
  }

  @Test
  void shouldResolvePositionalParameterNameAfterSpecialParameter() {
    try (SqlSession sqlSession = sqlSessionFactory.openSession()) {
      Mapper mapper = sqlSession.getMapper(Mapper.class);
      mapper.insertFoo(new RowBounds(), null);
      sqlSession.commit();
      assertEquals("FROM_FOO_TYPE_HANDLER", mapper.selectName(1));
    }
  }

  @Test
  void shouldResolveCollectionAliasAfterSpecialParameter() {
    try (SqlSession sqlSession = sqlSessionFactory.openSession()) {
      Mapper mapper = sqlSession.getMapper(Mapper.class);
      mapper.insertList(new RowBounds(), Arrays.asList("a", "b"));
      sqlSession.commit();
      assertEquals("FROM_LIST_TYPE_HANDLER", mapper.selectName(2));
    }
  }

  interface Mapper {
    // @formatter:off
    @Insert("insert into names (id, name) values (1, #{param1,jdbcType=VARCHAR})")
    int insertFoo(RowBounds rowBounds, @Param("foo") Foo foo);

    @Insert("insert into names (id, name) values (2, #{list})")
    int insertList(RowBounds rowBounds, List<String> values);

    @Select("select name from names where id = #{id}")
    String selectName(int id);
    // @formatter:on
  }

  static class Foo {
  }

  static class FooTypeHandler implements TypeHandler<Foo> {
    @Override
    public void setParameter(PreparedStatement ps, int i, Foo parameter, JdbcType jdbcType) throws SQLException {
      ps.setString(i, "FROM_FOO_TYPE_HANDLER");
    }

    @Override
    public Foo getResult(ResultSet rs, String columnName) throws SQLException {
      return null;
    }

    @Override
    public Foo getResult(ResultSet rs, int columnIndex) throws SQLException {
      return null;
    }

    @Override
    public Foo getResult(CallableStatement cs, int columnIndex) throws SQLException {
      return null;
    }
  }

  static class ListTypeHandler implements TypeHandler<List<String>> {
    @Override
    public void setParameter(PreparedStatement ps, int i, List<String> parameter, JdbcType jdbcType)
        throws SQLException {
      ps.setString(i, "FROM_LIST_TYPE_HANDLER");
    }

    @Override
    public List<String> getResult(ResultSet rs, String columnName) throws SQLException {
      return null;
    }

    @Override
    public List<String> getResult(ResultSet rs, int columnIndex) throws SQLException {
      return null;
    }

    @Override
    public List<String> getResult(CallableStatement cs, int columnIndex) throws SQLException {
      return null;
    }
  }
}
