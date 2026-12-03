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
package org.apache.ibatis.executor.resultset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import org.apache.ibatis.builder.StaticSqlSource;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.executor.ExecutorException;
import org.apache.ibatis.executor.parameter.ParameterHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ResultMap;
import org.apache.ibatis.mapping.ResultMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.TypeHandler;
import org.apache.ibatis.type.TypeHandlerRegistry;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DefaultResultSetHandlerTest {

  @Mock
  private Statement stmt;
  @Mock
  private ResultSet rs;
  @Mock
  private ResultSetMetaData rsmd;
  @Mock
  private Connection conn;
  @Mock
  private DatabaseMetaData dbmd;

  /**
   * Contrary to the spec, some drivers require case-sensitive column names when getting result.
   *
   * @see <a href="https://github.com/mybatis/old-google-code-issues/issues/557">Issue 557</a>
   */
  @Test
  void shouldRetainColumnNameCase() throws Exception {

    final MappedStatement ms = getMappedStatement();

    final Executor executor = null;
    final ParameterHandler parameterHandler = null;
    final ResultHandler resultHandler = null;
    final BoundSql boundSql = null;
    final RowBounds rowBounds = new RowBounds(0, 100);
    final DefaultResultSetHandler fastResultSetHandler = new DefaultResultSetHandler(executor, ms, parameterHandler,
        resultHandler, boundSql, rowBounds);

    when(stmt.getResultSet()).thenReturn(rs);
    when(rs.getMetaData()).thenReturn(rsmd);
    when(rs.getType()).thenReturn(ResultSet.TYPE_FORWARD_ONLY);
    when(rs.next()).thenReturn(true).thenReturn(false);
    when(rs.getInt("CoLuMn1")).thenReturn(100);
    when(rsmd.getColumnCount()).thenReturn(1);
    when(rsmd.getColumnLabel(1)).thenReturn("CoLuMn1");
    when(rsmd.getColumnType(1)).thenReturn(Types.INTEGER);
    when(rsmd.getColumnClassName(1)).thenReturn(Integer.class.getCanonicalName());

    final List<Object> results = fastResultSetHandler.handleResultSets(stmt);
    assertEquals(1, results.size());
    assertEquals(100, ((HashMap) results.get(0)).get("cOlUmN1"));
  }

  @Test
  void shouldThrowExceptionWithColumnName() throws Exception {
    final MappedStatement ms = getMappedStatement();
    final RowBounds rowBounds = new RowBounds(0, 100);

    final DefaultResultSetHandler defaultResultSetHandler = new DefaultResultSetHandler(null/* executor */, ms,
        null/* parameterHandler */, null/* resultHandler */, null/* boundSql */, rowBounds);

    final ResultSetWrapper rsw = mock(ResultSetWrapper.class);
    when(rsw.getResultSet()).thenReturn(mock(ResultSet.class));

    final ResultMapping resultMapping = mock(ResultMapping.class);
    final TypeHandler typeHandler = mock(TypeHandler.class);
    when(resultMapping.getColumn()).thenReturn("column");
    when(resultMapping.getTypeHandler()).thenReturn(typeHandler);
    when(typeHandler.getResult(any(ResultSet.class), any(String.class))).thenThrow(new SQLException("exception"));
    List<ResultMapping> constructorMappings = List.of(resultMapping);

    ExecutorException e = Assertions.assertThrows(ExecutorException.class,
        () -> defaultResultSetHandler.createParameterizedResultObject(rsw, null/* resultType */, constructorMappings,
            null/* constructorArgTypes */, null/* constructorArgs */, null/* columnPrefix */, false,
            /* useCollectionConstructorInjection */ null/* parentRowKey */));
    Assertions.assertTrue(e.getMessage().contains("mapping: " + resultMapping.toString()));
  }

  @Test
  void shouldMaterializeNestedCursorWhenResultHandlerIsProvided() throws Exception {
    final Configuration config = new Configuration();
    final ResultMap bookMap = new ResultMap.Builder(config, "bookMap", Book.class,
        List.of(new ResultMapping.Builder(config, "id", "id", Integer.class).build(),
            new ResultMapping.Builder(config, "name", "name", String.class).build())).build();
    config.addResultMap(bookMap);
    final ResultMap authorMap = new ResultMap.Builder(config, "authorMap", Author.class,
        List.of(new ResultMapping.Builder(config, "id", "id", Integer.class).build(),
            new ResultMapping.Builder(config, "books", "books", List.class).jdbcType(JdbcType.CURSOR)
                .nestedResultMapId("bookMap").build())).build();
    config.addResultMap(authorMap);
    final MappedStatement ms = new MappedStatement.Builder(config, "selectAuthors",
        new StaticSqlSource(config, "select id, books from authors"), SqlCommandType.SELECT)
            .resultMaps(List.of(authorMap)).build();

    final ResultSet nestedRs = mock(ResultSet.class);
    final ResultSetMetaData nestedRsmd = mock(ResultSetMetaData.class);
    when(nestedRs.getMetaData()).thenReturn(nestedRsmd);
    when(nestedRs.getType()).thenReturn(ResultSet.TYPE_FORWARD_ONLY);
    when(nestedRs.next()).thenReturn(true).thenReturn(true).thenReturn(false);
    when(nestedRs.getInt("id")).thenReturn(1).thenReturn(2);
    when(nestedRs.getString("name")).thenReturn("C#").thenReturn("Java");
    when(nestedRsmd.getColumnCount()).thenReturn(2);
    when(nestedRsmd.getColumnLabel(1)).thenReturn("id");
    when(nestedRsmd.getColumnType(1)).thenReturn(Types.INTEGER);
    when(nestedRsmd.getColumnClassName(1)).thenReturn(Integer.class.getName());
    when(nestedRsmd.getColumnLabel(2)).thenReturn("name");
    when(nestedRsmd.getColumnType(2)).thenReturn(Types.VARCHAR);
    when(nestedRsmd.getColumnClassName(2)).thenReturn(String.class.getName());

    when(rs.getMetaData()).thenReturn(rsmd);
    when(rs.getType()).thenReturn(ResultSet.TYPE_FORWARD_ONLY);
    when(rs.next()).thenReturn(true).thenReturn(false);
    when(rs.getInt("id")).thenReturn(1);
    when(rs.getObject("books", ResultSet.class)).thenReturn(nestedRs);
    when(rsmd.getColumnCount()).thenReturn(2);
    when(rsmd.getColumnLabel(1)).thenReturn("id");
    when(rsmd.getColumnType(1)).thenReturn(Types.INTEGER);
    when(rsmd.getColumnClassName(1)).thenReturn(Integer.class.getName());
    when(rsmd.getColumnLabel(2)).thenReturn("books");
    when(rsmd.getColumnType(2)).thenReturn(Types.REF_CURSOR);
    when(rsmd.getColumnClassName(2)).thenReturn(ResultSet.class.getName());

    final List<Object> handledResults = new ArrayList<>();
    final ResultHandler<Object> resultHandler = resultContext -> handledResults.add(resultContext.getResultObject());
    final DefaultResultSetHandler handler = new DefaultResultSetHandler(null/* executor */, ms,
        null/* parameterHandler */, resultHandler, null/* boundSql */, RowBounds.DEFAULT);

    when(stmt.getResultSet()).thenReturn(rs);
    handler.handleResultSets(stmt);

    assertEquals(1, handledResults.size());
    final Author author = (Author) handledResults.get(0);
    assertEquals(1, author.getId());
    assertEquals(2, author.getBooks().size());
    assertEquals(1, author.getBooks().get(0).getId());
    assertEquals("C#", author.getBooks().get(0).getName());
    assertEquals(2, author.getBooks().get(1).getId());
    assertEquals("Java", author.getBooks().get(1).getName());
  }

  MappedStatement getMappedStatement() {
    final Configuration config = new Configuration();
    final TypeHandlerRegistry registry = config.getTypeHandlerRegistry();
    return new MappedStatement.Builder(config, "testSelect", new StaticSqlSource(config, "some select statement"),
        SqlCommandType.SELECT).resultMaps(new ArrayList<ResultMap>() {
          private static final long serialVersionUID = 1L;
          {
            add(new ResultMap.Builder(config, "testMap", HashMap.class, new ArrayList<ResultMapping>() {
              private static final long serialVersionUID = 1L;
              {
                add(new ResultMapping.Builder(config, "cOlUmN1", "CoLuMn1", registry.getTypeHandler(Integer.class))
                    .build());
              }
            }).build());
          }
        }).build();
  }

  public static class Author {

    private Integer id;
    private List<Book> books;

    public Integer getId() {
      return id;
    }

    public void setId(Integer id) {
      this.id = id;
    }

    public List<Book> getBooks() {
      return books;
    }

    public void setBooks(List<Book> books) {
      this.books = books;
    }
  }

  public static class Book {

    private Integer id;
    private String name;

    public Integer getId() {
      return id;
    }

    public void setId(Integer id) {
      this.id = id;
    }

    public String getName() {
      return name;
    }

    public void setName(String name) {
      this.name = name;
    }
  }

}
