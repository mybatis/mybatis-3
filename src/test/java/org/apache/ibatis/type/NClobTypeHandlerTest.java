/*
 *    Copyright 2009-2024 the original author or authors.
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
package org.apache.ibatis.type;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.Reader;
import java.sql.NClob;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;

import org.apache.ibatis.executor.result.ResultMapException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;

class NClobTypeHandlerTest extends BaseTypeHandlerTest {

  private static final TypeHandler<String> TYPE_HANDLER = new NClobTypeHandler();

  @Mock
  protected NClob nclob;

  @Override
  @Test
  public void shouldSetParameter() throws Exception {
    TYPE_HANDLER.setParameter(ps, 1, "Hello", null);
    verify(ps).setNCharacterStream(ArgumentMatchers.eq(1), ArgumentMatchers.any(Reader.class), ArgumentMatchers.eq(5L));
  }

  @Override
  @Test
  public void shouldGetResultFromResultSetByName() throws Exception {
    when(rs.getNClob("column")).thenReturn(nclob);
    when(nclob.length()).thenReturn(3L);
    when(nclob.getSubString(1, 3)).thenReturn("Hello");
    assertEquals("Hello", TYPE_HANDLER.getResult(rs, "column"));
    verify(nclob).free();
  }

  @Override
  @Test
  public void shouldGetResultNullFromResultSetByName() throws Exception {
    when(rs.getNClob("column")).thenReturn(null);
    assertNull(TYPE_HANDLER.getResult(rs, "column"));
  }

  @Override
  @Test
  public void shouldGetResultFromResultSetByPosition() throws Exception {
    when(rs.getNClob(1)).thenReturn(nclob);
    when(nclob.length()).thenReturn(3L);
    when(nclob.getSubString(1, 3)).thenReturn("Hello");
    assertEquals("Hello", TYPE_HANDLER.getResult(rs, 1));
    verify(nclob).free();
  }

  @Override
  @Test
  public void shouldGetResultNullFromResultSetByPosition() throws Exception {
    when(rs.getNClob(1)).thenReturn(null);
    assertNull(TYPE_HANDLER.getResult(rs, 1));
  }

  @Override
  @Test
  public void shouldGetResultFromCallableStatement() throws Exception {
    when(cs.getNClob(1)).thenReturn(nclob);
    when(nclob.length()).thenReturn(3L);
    when(nclob.getSubString(1, 3)).thenReturn("Hello");
    assertEquals("Hello", TYPE_HANDLER.getResult(cs, 1));
    verify(nclob).free();
  }

  @Override
  @Test
  public void shouldGetResultNullFromCallableStatement() throws Exception {
    when(cs.getNClob(1)).thenReturn(null);
    assertNull(TYPE_HANDLER.getResult(cs, 1));
  }

  @Test
  void shouldIgnoreUnsupportedFree() throws Exception {
    when(rs.getNClob("column")).thenReturn(nclob);
    when(nclob.length()).thenReturn(3L);
    when(nclob.getSubString(1, 3)).thenReturn("Hello");
    doThrow(new SQLFeatureNotSupportedException()).when(nclob).free();
    assertEquals("Hello", TYPE_HANDLER.getResult(rs, "column"));
  }

  @Test
  void shouldPropagateFreeFailureAfterSuccessfulRead() throws Exception {
    when(rs.getNClob("column")).thenReturn(nclob);
    when(nclob.length()).thenReturn(3L);
    when(nclob.getSubString(1, 3)).thenReturn("Hello");
    SQLException freeFailure = new SQLException("free failed");
    doThrow(freeFailure).when(nclob).free();
    ResultMapException actual = assertThrows(ResultMapException.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(freeFailure, actual.getCause());
  }

  @Test
  void shouldPreserveReadFailureWhenFreeAlsoFails() throws Exception {
    when(rs.getNClob("column")).thenReturn(nclob);
    when(nclob.length()).thenReturn(3L);
    SQLException readFailure = new SQLException("read failed");
    when(nclob.getSubString(1, 3)).thenThrow(readFailure);
    SQLException freeFailure = new SQLException("free failed");
    doThrow(freeFailure).when(nclob).free();
    ResultMapException actual = assertThrows(ResultMapException.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(readFailure, actual.getCause());
    assertSame(freeFailure, actual.getCause().getSuppressed()[0]);
  }


  @Test
  void shouldFreeResourceWhenReadFailsWithError() throws Exception {
    when(rs.getNClob("column")).thenReturn(nclob);
    when(nclob.length()).thenReturn(3L);
    NoClassDefFoundError readFailure = new NoClassDefFoundError("read failed");
    when(nclob.getSubString(1, 3)).thenThrow(readFailure);
    NoClassDefFoundError actual = assertThrows(NoClassDefFoundError.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(readFailure, actual);
    verify(nclob).free();
  }

  @Test
  void shouldPreserveReadErrorWhenFreeAlsoFails() throws Exception {
    when(rs.getNClob("column")).thenReturn(nclob);
    when(nclob.length()).thenReturn(3L);
    NoClassDefFoundError readFailure = new NoClassDefFoundError("read failed");
    when(nclob.getSubString(1, 3)).thenThrow(readFailure);
    SQLException freeFailure = new SQLException("free failed");
    doThrow(freeFailure).when(nclob).free();
    NoClassDefFoundError actual = assertThrows(NoClassDefFoundError.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(readFailure, actual);
    assertEquals(1, actual.getSuppressed().length);
    assertSame(freeFailure, actual.getSuppressed()[0]);
  }

  @Test
  void shouldPreserveReadFailureWhenFreeFailsWithRuntimeException() throws Exception {
    when(rs.getNClob("column")).thenReturn(nclob);
    when(nclob.length()).thenReturn(3L);
    SQLException readFailure = new SQLException("read failed");
    when(nclob.getSubString(1, 3)).thenThrow(readFailure);
    RuntimeException freeFailure = new RuntimeException("free failed");
    doThrow(freeFailure).when(nclob).free();
    ResultMapException actual = assertThrows(ResultMapException.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(readFailure, actual.getCause());
    assertSame(freeFailure, actual.getCause().getSuppressed()[0]);
  }

  @Test
  void shouldPreserveReadFailureWhenFreeFailsWithError() throws Exception {
    when(rs.getNClob("column")).thenReturn(nclob);
    when(nclob.length()).thenReturn(3L);
    SQLException readFailure = new SQLException("read failed");
    when(nclob.getSubString(1, 3)).thenThrow(readFailure);
    NoClassDefFoundError freeFailure = new NoClassDefFoundError("free failed");
    doThrow(freeFailure).when(nclob).free();
    ResultMapException actual = assertThrows(ResultMapException.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(readFailure, actual.getCause());
    assertSame(freeFailure, actual.getCause().getSuppressed()[0]);
  }

  @Test
  void shouldNotSelfSuppressWhenFreeFailsWithSameException() throws Exception {
    when(rs.getNClob("column")).thenReturn(nclob);
    when(nclob.length()).thenReturn(3L);
    SQLException failure = new SQLException("read and free failed");
    when(nclob.getSubString(1, 3)).thenThrow(failure);
    doThrow(failure).when(nclob).free();
    ResultMapException actual = assertThrows(ResultMapException.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(failure, actual.getCause());
    assertEquals(0, actual.getCause().getSuppressed().length);
  }

  @Test
  void shouldFreeResourceWhenReadFailsWithRuntimeException() throws Exception {
    when(rs.getNClob("column")).thenReturn(nclob);
    when(nclob.length()).thenReturn(3L);
    RuntimeException readFailure = new RuntimeException("read failed");
    when(nclob.getSubString(1, 3)).thenThrow(readFailure);
    ResultMapException actual = assertThrows(ResultMapException.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(readFailure, actual.getCause());
    verify(nclob).free();
  }

  @Test
  void shouldIgnoreUnsupportedFreeWhenReadFails() throws Exception {
    when(rs.getNClob("column")).thenReturn(nclob);
    when(nclob.length()).thenReturn(3L);
    SQLException readFailure = new SQLException("read failed");
    when(nclob.getSubString(1, 3)).thenThrow(readFailure);
    doThrow(new SQLFeatureNotSupportedException()).when(nclob).free();
    ResultMapException actual = assertThrows(ResultMapException.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(readFailure, actual.getCause());
    assertEquals(0, actual.getCause().getSuppressed().length);
  }

}
