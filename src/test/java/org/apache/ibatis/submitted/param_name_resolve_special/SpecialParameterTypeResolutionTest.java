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
package org.apache.ibatis.submitted.param_name_resolve_special;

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
 * Functional tests for issue #3769.
 * <p>
 * When a mapper method declares a special parameter ({@link RowBounds} or {@code ResultHandler}), that parameter is
 * excluded from the resolved parameter names but still occupies a position in the actual parameter array. This shifts
 * the indices, which used to make {@code ParamNameResolver.getType()} return the wrong type. The resolved type drives
 * the {@link TypeHandler} that MyBatis selects, so these tests register custom type handlers keyed on the parameter's
 * actual type and assert that the value written to the database went through the expected handler. The assertions fail
 * when the fix in {@code ParamNameResolver} is reverted, which is what distinguishes these from plain value tests.
 */
class SpecialParameterTypeResolutionTest {

  private static SqlSessionFactory sqlSessionFactory;

  @BeforeAll
  static void setUp() throws Exception {
    try (Reader reader = Resources
        .getResourceAsReader("org/apache/ibatis/submitted/param_name_resolve_special/mybatis-config.xml")) {
      sqlSessionFactory = new SqlSessionFactoryBuilder().build(reader);
    }
    // The type handlers must be registered before the mapper is parsed, because the parameter type
    // (and therefore the handler) is resolved from ParamNameResolver.getType() at parse time.
    sqlSessionFactory.getConfiguration().getTypeHandlerRegistry().register(Tag.class, new TagTypeHandler());
    sqlSessionFactory.getConfiguration().getTypeHandlerRegistry().register(List.class, new TagListTypeHandler());
    sqlSessionFactory.getConfiguration().addMapper(Mapper.class);

    try (Connection conn = sqlSessionFactory.getConfiguration().getEnvironment().getDataSource().getConnection();
        Reader reader = Resources
            .getResourceAsReader("org/apache/ibatis/submitted/param_name_resolve_special/CreateDB.sql")) {
      ScriptRunner runner = new ScriptRunner(conn);
      runner.setLogWriter(null);
      runner.runScript(reader);
    }
  }

  // Bug 1 in #3769: the sole non-special parameter type must be read from its declaration index, not
  // index 0, so the 'list'/'collection' aliases resolve to the List type and #{list} is written by
  // TagListTypeHandler.
  @Test
  void shouldResolveCollectionAliasAfterSpecialParameter() {
    try (SqlSession sqlSession = sqlSessionFactory.openSession()) {
      Mapper mapper = sqlSession.getMapper(Mapper.class);
      mapper.insertByListAlias(new RowBounds(0, 5), Arrays.asList("a", "b"));
      sqlSession.commit();
      assertEquals("FROM_TAG_LIST_HANDLER", mapper.selectName(1));
    }
  }

  // Bug 2 in #3769: a special parameter shifts the declaration indices, so 'paramN' must be resolved
  // positionally over the actual parameters. For insertByPositional(Tag, RowBounds, List) the List is
  // positionally param2, so #{param2} must resolve to the List type and be written by
  // TagListTypeHandler. The List is used (rather than the Tag at param1) because the resolved build
  // time type is only observable when the runtime value class (ArrayList) is not itself directly
  // registered - which is the case for List but not for Tag.
  @Test
  void shouldResolvePositionalParamNameWhenSpecialParameterShiftsIndex() {
    try (SqlSession sqlSession = sqlSessionFactory.openSession()) {
      Mapper mapper = sqlSession.getMapper(Mapper.class);
      mapper.insertByPositional(new Tag(), new RowBounds(0, 5), Arrays.asList("a", "b"));
      sqlSession.commit();
      assertEquals("FROM_TAG_LIST_HANDLER", mapper.selectName(2));
    }
  }

  interface Mapper {
    @Insert("insert into names (id, name) values (1, #{list})")
    int insertByListAlias(RowBounds rowBounds, List<String> values);

    @Insert("insert into names (id, name) values (2, #{param2})")
    int insertByPositional(@Param("tag") Tag tag, RowBounds rowBounds, @Param("values") List<String> values);

    @Select("select name from names where id = #{id}")
    String selectName(int id);
  }

  static class Tag {
  }

  static class TagTypeHandler implements TypeHandler<Tag> {
    @Override
    public void setParameter(PreparedStatement ps, int i, Tag parameter, JdbcType jdbcType) throws SQLException {
      ps.setString(i, "FROM_TAG_HANDLER");
    }

    @Override
    public Tag getResult(ResultSet rs, String columnName) throws SQLException {
      return null;
    }

    @Override
    public Tag getResult(ResultSet rs, int columnIndex) throws SQLException {
      return null;
    }

    @Override
    public Tag getResult(CallableStatement cs, int columnIndex) throws SQLException {
      return null;
    }
  }

  static class TagListTypeHandler implements TypeHandler<List<String>> {
    @Override
    public void setParameter(PreparedStatement ps, int i, List<String> parameter, JdbcType jdbcType)
        throws SQLException {
      ps.setString(i, "FROM_TAG_LIST_HANDLER");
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
