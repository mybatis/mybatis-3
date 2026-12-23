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

import java.lang.reflect.Type;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.ResultMap;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.ObjectTypeHandler;
import org.apache.ibatis.type.TypeHandler;
import org.apache.ibatis.type.TypeHandlerRegistry;
import org.gaul.modernizer_maven_annotations.SuppressModernizer;

/**
 * @author Iwao AVE!
 */
public class ResultSetWrapper {

  private final ResultSet resultSet;
  private final TypeHandlerRegistry typeHandlerRegistry;
  private final List<String> columnNames = new ArrayList<>();
  private final List<String> classNames = new ArrayList<>();
  private final List<JdbcType> jdbcTypes = new ArrayList<>();
  private final Map<String, Map<Type, TypeHandler<?>>> typeHandlerMap = new HashMap<>();
  private final Map<Integer, Map<Type, TypeHandler<?>>> indexedTypeHandlerMap = new HashMap<>();
  private BitSet repeatedColumns;
  private final Map<String, Set<String>> repeatedConstructorColumns = new HashMap<>();
  private final Map<String, Set<String>> mappedColumnNamesMap = new HashMap<>();
  private final Map<String, List<String>> unMappedColumnNamesMap = new HashMap<>();

  public ResultSetWrapper(ResultSet rs, Configuration configuration) throws SQLException {
    this.typeHandlerRegistry = configuration.getTypeHandlerRegistry();
    this.resultSet = rs;
    final ResultSetMetaData metaData = rs.getMetaData();
    final int columnCount = metaData.getColumnCount();
    for (int i = 1; i <= columnCount; i++) {
      columnNames.add(configuration.isUseColumnLabel() ? metaData.getColumnLabel(i) : metaData.getColumnName(i));
      jdbcTypes.add(JdbcType.forCode(metaData.getColumnType(i)));
      classNames.add(metaData.getColumnClassName(i));
    }
  }

  public ResultSet getResultSet() {
    return resultSet;
  }

  public List<String> getColumnNames() {
    return this.columnNames;
  }

  // gh-699: List.copyOf() is NG because classNames could contain null.
  @SuppressModernizer
  public List<String> getClassNames() {
    return Collections.unmodifiableList(classNames);
  }

  public List<JdbcType> getJdbcTypes() {
    return jdbcTypes;
  }

  public JdbcType getJdbcType(String columnName) {
    int columnIndex = getColumnIndex(columnName);
    return columnIndex == -1 ? null : jdbcTypes.get(columnIndex);
  }

  /**
   * Gets the type handler to use when reading the result set. Tries to get from the TypeHandlerRegistry by searching
   * for the property type. If not found it gets the column JDBC type and tries to get a handler for it.
   *
   * @param propertyType
   *          the property type
   * @param columnName
   *          the column name
   *
   * @return the type handler
   */
  public TypeHandler<?> getTypeHandler(Type propertyType, String columnName) {
    return typeHandlerMap.computeIfAbsent(columnName, colName -> new HashMap<>()).computeIfAbsent(propertyType,
        propType -> resolveTypeHandler(propType, getColumnIndex(columnName)));
  }

  /**
   * Gets the type handler for the column at the specified position. Unlike the name based lookup, this can tell columns
   * with the same name apart.
   *
   * @param propertyType
   *          the property type
   * @param columnIndex
   *          the zero-based column index
   *
   * @return the type handler
   */
  TypeHandler<?> getTypeHandler(Type propertyType, int columnIndex) {
    return indexedTypeHandlerMap.computeIfAbsent(columnIndex, index -> new HashMap<>()).computeIfAbsent(propertyType,
        propType -> resolveTypeHandler(propType, columnIndex));
  }

  private TypeHandler<?> resolveTypeHandler(Type propertyType, int index) {
    if (index == -1) {
      return ObjectTypeHandler.INSTANCE;
    }

    JdbcType jdbcType = jdbcTypes.get(index);
    TypeHandler<?> handler = typeHandlerRegistry.getTypeHandler(propertyType, jdbcType, null);
    if (handler != null) {
      return handler;
    }

    Class<?> javaType = resolveClass(classNames.get(index));
    if (propertyType != null && javaType != null
        && !(propertyType instanceof Class && ((Class<?>) propertyType).isAssignableFrom(javaType))) {
      // Clearly incompatible
      return null;
    }

    if (javaType != null) {
      handler = typeHandlerRegistry.getTypeHandler(javaType, jdbcType, null);
    }
    if (handler == null) {
      handler = typeHandlerRegistry.getTypeHandler(jdbcType);
    }
    return handler == null ? ObjectTypeHandler.INSTANCE : handler;
  }

  static Class<?> resolveClass(String className) {
    try {
      // #699 className could be null
      if (className != null) {
        return Resources.classForName(className);
      }
    } catch (ClassNotFoundException e) {
      // ignore
    }
    return null;
  }

  /**
   * Returns whether an earlier column has the same name as the column at the specified position.
   *
   * @param columnIndex
   *          the zero-based column index
   *
   * @return {@code true} if the name refers to an earlier column
   */
  boolean isRepeatedColumn(int columnIndex) {
    if (repeatedColumns == null) {
      repeatedColumns = new BitSet();
      for (int i = 0; i < columnNames.size(); i++) {
        repeatedColumns.set(i, getColumnIndex(columnNames.get(i)) != i);
      }
    }
    return repeatedColumns.get(columnIndex);
  }

  /**
   * Gets the names of repeated columns that were passed by position to the constructor parameter with the same name.
   *
   * @return the column names for each result map ID and column prefix
   */
  Map<String, Set<String>> getRepeatedConstructorColumns() {
    return repeatedConstructorColumns;
  }

  private int getColumnIndex(String columnName) {
    for (int i = 0; i < columnNames.size(); i++) {
      if (columnNames.get(i).equalsIgnoreCase(columnName)) {
        return i;
      }
    }
    return -1;
  }

  private void loadMappedAndUnmappedColumnNames(ResultMap resultMap, String columnPrefix) throws SQLException {
    Set<String> mappedColumnNames = new HashSet<>();
    List<String> unmappedColumnNames = new ArrayList<>();
    final String upperColumnPrefix = columnPrefix == null ? null : columnPrefix.toUpperCase(Locale.ENGLISH);
    final Set<String> mappedColumns = prependPrefixes(resultMap.getMappedColumns(), upperColumnPrefix);
    for (String columnName : columnNames) {
      final String upperColumnName = columnName.toUpperCase(Locale.ENGLISH);
      if (mappedColumns.contains(upperColumnName)) {
        mappedColumnNames.add(upperColumnName);
      } else {
        unmappedColumnNames.add(columnName);
      }
    }
    mappedColumnNamesMap.put(getMapKey(resultMap, columnPrefix), mappedColumnNames);
    unMappedColumnNamesMap.put(getMapKey(resultMap, columnPrefix), unmappedColumnNames);
  }

  public Set<String> getMappedColumnNames(ResultMap resultMap, String columnPrefix) throws SQLException {
    Set<String> mappedColumnNames = mappedColumnNamesMap.get(getMapKey(resultMap, columnPrefix));
    if (mappedColumnNames == null) {
      loadMappedAndUnmappedColumnNames(resultMap, columnPrefix);
      mappedColumnNames = mappedColumnNamesMap.get(getMapKey(resultMap, columnPrefix));
    }
    return mappedColumnNames;
  }

  public List<String> getUnmappedColumnNames(ResultMap resultMap, String columnPrefix) throws SQLException {
    List<String> unMappedColumnNames = unMappedColumnNamesMap.get(getMapKey(resultMap, columnPrefix));
    if (unMappedColumnNames == null) {
      loadMappedAndUnmappedColumnNames(resultMap, columnPrefix);
      unMappedColumnNames = unMappedColumnNamesMap.get(getMapKey(resultMap, columnPrefix));
    }
    return unMappedColumnNames;
  }

  private String getMapKey(ResultMap resultMap, String columnPrefix) {
    return resultMap.getId() + ":" + columnPrefix;
  }

  private Set<String> prependPrefixes(Set<String> columnNames, String prefix) {
    if (columnNames == null || columnNames.isEmpty() || prefix == null || prefix.length() == 0) {
      return columnNames;
    }
    final Set<String> prefixed = new HashSet<>();
    for (String columnName : columnNames) {
      prefixed.add(prefix + columnName);
    }
    return prefixed;
  }

}
