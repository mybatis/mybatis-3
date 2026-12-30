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
package org.apache.ibatis.submitted.param_name_resolve;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.Reader;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.jdbc.ScriptRunner;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ActualParamNameTest {

  private static SqlSessionFactory sqlSessionFactory;

  @BeforeAll
  static void setUp() throws Exception {
    // create an SqlSessionFactory
    try (Reader reader = Resources
        .getResourceAsReader("org/apache/ibatis/submitted/param_name_resolve/mybatis-config.xml")) {
      sqlSessionFactory = new SqlSessionFactoryBuilder().build(reader);
      sqlSessionFactory.getConfiguration().addMapper(Mapper.class);
    }

    // populate in-memory database
    try (Connection conn = sqlSessionFactory.getConfiguration().getEnvironment().getDataSource().getConnection();
        Reader reader = Resources.getResourceAsReader("org/apache/ibatis/submitted/param_name_resolve/CreateDB.sql")) {
      ScriptRunner runner = new ScriptRunner(conn);
      runner.setLogWriter(null);
      runner.runScript(reader);
    }
  }

  @Test
  void singleListParameterWhenUseActualParamNameIsTrue() {
    try (SqlSession sqlSession = sqlSessionFactory.openSession()) {
      Mapper mapper = sqlSession.getMapper(Mapper.class);
      // use actual name
      {
        long count = mapper.getUserCountUsingList(Arrays.asList(1, 2));
        assertEquals(2, count);
      }
      // use 'collection' as alias
      {
        long count = mapper.getUserCountUsingListWithAliasIsCollection(Arrays.asList(1, 2));
        assertEquals(2, count);
      }
      // use 'list' as alias
      {
        long count = mapper.getUserCountUsingListWithAliasIsList(Arrays.asList(1, 2));
        assertEquals(2, count);
      }
      // use actual name #2693
      {
        long count = mapper.getUserCountUsingList_RowBounds(new RowBounds(0, 5), Arrays.asList(1, 2));
        assertEquals(2, count);
      }
    }
  }

  @Test
  void singleArrayParameterWhenUseActualParamNameIsTrue() {
    try (SqlSession sqlSession = sqlSessionFactory.openSession()) {
      Mapper mapper = sqlSession.getMapper(Mapper.class);
      // use actual name
      {
        long count = mapper.getUserCountUsingArray(1, 2);
        assertEquals(2, count);
      }
      // use 'array' as alias
      {
        long count = mapper.getUserCountUsingArrayWithAliasArray(1, 2);
        assertEquals(2, count);
      }
    }
  }

  @Test
  void wildcardAndGenericArrayParameters() {
    try (SqlSession sqlSession = sqlSessionFactory.openSession()) {
      Mapper mapper = sqlSession.getMapper(Mapper.class);
      assertEquals(1, mapper.getUserCountUsingWildcardList(List.of(1), "User1"));
      assertEquals(1, mapper.getUserCountUsingWildcardMap(Map.of("id", new User(2)), "User2"));
      @SuppressWarnings("unchecked")
      List<Integer>[] ids = new List[] { List.of(3) };
      assertEquals(1, mapper.getUserCountUsingGenericArray(ids, "User3"));
    }
  }

  public static class User {
    private final Integer id;

    User(Integer id) {
      this.id = id;
    }

    public Integer getId() {
      return id;
    }
  }

  public static class FirstIdTypeHandler extends BaseTypeHandler<List<Integer>[]> {
    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, List<Integer>[] parameter, JdbcType jdbcType)
        throws SQLException {
      ps.setInt(i, parameter[0].get(0));
    }

    @Override
    public List<Integer>[] getNullableResult(ResultSet rs, String columnName) {
      return null;
    }

    @Override
    public List<Integer>[] getNullableResult(ResultSet rs, int columnIndex) {
      return null;
    }

    @Override
    public List<Integer>[] getNullableResult(CallableStatement cs, int columnIndex) {
      return null;
    }
  }

  interface Mapper {
    // @formatter:off
    @Select({
        "<script>",
        "  select count(*) from users u where u.id in",
        "  <foreach item='item' index='index' collection='ids' open='(' separator=',' close=')'>",
        "    #{item}",
        "  </foreach>",
        "</script>"
      })
    // @formatter:on
    Long getUserCountUsingList(List<Integer> ids);

    // @formatter:off
    @Select({
        "<script>",
        "  select count(*) from users u where u.id in",
        "  <foreach item='item' index='index' collection='collection' open='(' separator=',' close=')'>",
        "    #{item}",
        "  </foreach>",
        "</script>"
      })
    // @formatter:on
    Long getUserCountUsingListWithAliasIsCollection(List<Integer> ids);

    // @formatter:off
    @Select({
        "<script>",
        "  select count(*) from users u where u.id in",
        "  <foreach item='item' index='index' collection='list' open='(' separator=',' close=')'>",
        "    #{item}",
        "  </foreach>",
        "</script>"
      })
    // @formatter:on
    Long getUserCountUsingListWithAliasIsList(List<Integer> ids);

    // @formatter:off
    @Select({
        "<script>",
        "  select count(*) from users u where u.id in",
        "  <foreach item='item' index='index' collection='ids' open='(' separator=',' close=')'>",
        "    #{item}",
        "  </foreach>",
        "</script>"
      })
    // @formatter:on
    Long getUserCountUsingArray(Integer... ids);

    // @formatter:off
    @Select({
        "<script>",
        "  select count(*) from users u where u.id in",
        "  <foreach item='item' index='index' collection='array' open='(' separator=',' close=')'>",
        "    #{item}",
        "  </foreach>",
        "</script>"
      })
    // @formatter:on
    Long getUserCountUsingArrayWithAliasArray(Integer... ids);

    // @formatter:off
    @Select({
        "<script>",
        "  select count(*) from users u where u.id in",
        "  <foreach item='item' index='index' collection='ids' open='(' separator=',' close=')'>",
        "    #{item}",
        "  </foreach>",
        "</script>"
      })
    // @formatter:on
    Long getUserCountUsingList_RowBounds(RowBounds rowBounds, List<Integer> ids);

    @Select("select count(*) from users where id = #{ids[0]} and name = #{name}")
    long getUserCountUsingWildcardList(@Param("ids") List<? extends Number> ids, @Param("name") String name);

    @Select("select count(*) from users where id = #{users[id].id} and name = #{name}")
    long getUserCountUsingWildcardMap(@Param("users") Map<String, ? extends User> users, @Param("name") String name);

    // @formatter:off
    @Select({
        "select count(*) from users where id = #{ids,typeHandler=",
        "org.apache.ibatis.submitted.param_name_resolve.ActualParamNameTest$FirstIdTypeHandler",
        "} and name = #{name}"
      })
    // @formatter:on
    long getUserCountUsingGenericArray(@Param("ids") List<Integer>[] ids, @Param("name") String name);
  }

}
