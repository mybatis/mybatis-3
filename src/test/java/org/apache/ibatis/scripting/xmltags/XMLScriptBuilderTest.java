/*
 *    Copyright 2009-2025 the original author or authors.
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

package org.apache.ibatis.scripting.xmltags;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.ibatis.builder.BuilderException;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlSource;
import org.apache.ibatis.parsing.XPathParser;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

class XMLScriptBuilderTest {

  @Test
  void shouldWhereInsertWhitespace() throws Exception {
    String xml = """
        <script>
        select * from user
        <where><if test="1==1">and id = 1</if><if test="1==1">and id > 0</if></where>
        <if test="1==1">and id = 1</if><if test="1==1">and id > 0</if>
        </script>
        """;
    SqlSource sqlSource = new XMLScriptBuilder(new Configuration(), new XPathParser(xml).evalNode("/script"))
        .parseScriptNode();
    assertThat(sqlSource.getBoundSql(1).getSql()).containsPattern(
        "(?m)^\\s*select \\* from user\\s+WHERE\\s+id = 1\\s+and id > 0\\s+and id = 1\\s+and id > 0\\s*$");
  }

  @Test
  void shouldThrowIfUnknownElementFound() {
    String xml = """
        <script>
        select * from user
        <choose>
        <when test="1==1">and id = 1</when>
        <otherwize>and id > 0</otherwize>
        </choose>
        </script>
        """;
    XMLScriptBuilder parser = new XMLScriptBuilder(new Configuration(), new XPathParser(xml).evalNode("/script"));
    assertThatThrownBy(parser::parseScriptNode).isInstanceOf(BuilderException.class)
        .hasMessage("Unknown element <otherwize> in SQL statement.");
  }

  @Test
  void shouldBindParametersInForEachOpenAndClose() {
    String xml = """
        <script>
        select * from user where
        <foreach collection="ids" item="id" open="tenant = #{tenant} and id in (" close=") and status = #{status}" separator=",">#{id}</foreach>
        </script>
        """;
    BoundSql boundSql = boundSqlOf(xml, Map.of("ids", List.of(11, 22), "tenant", 7, "status", "ok"));
    assertThat(normalize(boundSql.getSql()))
        .isEqualTo("select * from user where tenant = ? and id in ( ? , ? ) and status = ?");
    assertThat(boundSql.getParameterMappings()).extracting(ParameterMapping::getProperty).containsExactly("tenant",
        "id", "id", "status");
    assertThat(boundSql.getParameterMappings()).extracting(ParameterMapping::getValue).containsExactly(7, 11, 22, "ok");
  }

  @Test
  void shouldBindParametersInForEachSeparator() {
    String xml = """
        <script>
        select * from user where
        <foreach collection="ids" item="id" open="(" close=")" separator=" or #{pivot} = ">#{id}</foreach>
        </script>
        """;
    BoundSql boundSql = boundSqlOf(xml, Map.of("ids", List.of(11, 22), "pivot", 5));
    assertThat(normalize(boundSql.getSql())).isEqualTo("select * from user where ( ? or ? = ? )");
    assertThat(boundSql.getParameterMappings()).extracting(ParameterMapping::getProperty).containsExactly("id", "pivot",
        "id");
    assertThat(boundSql.getParameterMappings()).extracting(ParameterMapping::getValue).containsExactly(11, 5, 22);
  }

  @Test
  void shouldBindParametersInTrimPrefixAndSuffix() {
    String xml = """
        <script>
        select * from user
        <trim prefix="where tenant = #{tenant} and" prefixOverrides="and" suffix="and status = #{status}">
        <if test="true">and id = #{id}</if>
        </trim>
        </script>
        """;
    BoundSql boundSql = boundSqlOf(xml, Map.of("tenant", 7, "id", 11, "status", "ok"));
    assertThat(normalize(boundSql.getSql())).isEqualTo("select * from user where tenant = ? and id = ? and status = ?");
    assertThat(boundSql.getParameterMappings()).extracting(ParameterMapping::getProperty).containsExactly("tenant",
        "id", "status");
    assertThat(boundSql.getParameterMappings()).extracting(ParameterMapping::getValue).containsExactly(7, 11, "ok");
  }

  @Test
  void shouldNotAddParameterMappingsOfASkippedTrimPrefix() {
    String xml = """
        <script>
        select * from user
        <trim prefix="where tenant = #{tenant} and">
        <if test="false">and id = #{id}</if>
        </trim>
        where status = #{status}
        </script>
        """;
    BoundSql boundSql = boundSqlOf(xml, Map.of("tenant", 7, "id", 11, "status", "ok"));
    assertThat(normalize(boundSql.getSql())).isEqualTo("select * from user where status = ?");
    assertThat(boundSql.getParameterMappings()).extracting(ParameterMapping::getProperty).containsExactly("status");
  }

  private static BoundSql boundSqlOf(String xml, Map<String, Object> parameter) {
    SqlSource sqlSource = new XMLScriptBuilder(new Configuration(), new XPathParser(xml).evalNode("/script"))
        .parseScriptNode();
    return sqlSource.getBoundSql(new HashMap<>(parameter));
  }

  private static String normalize(String sql) {
    return sql.replaceAll("\\s+", " ").trim();
  }
}
