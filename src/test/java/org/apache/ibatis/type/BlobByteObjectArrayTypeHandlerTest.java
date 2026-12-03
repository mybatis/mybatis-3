/*
 *    Copyright 2009-2023 the original author or authors.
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;

import java.io.ByteArrayInputStream;
import java.sql.Blob;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;

import org.apache.ibatis.executor.result.ResultMapException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;

class BlobByteObjectArrayTypeHandlerTest extends BaseTypeHandlerTest {

  private static final TypeHandler<Byte[]> TYPE_HANDLER = new BlobByteObjectArrayTypeHandler();

  @Mock
  protected Blob blob;

  @Override
  @Test
  public void shouldSetParameter() throws Exception {
    final ArgumentCaptor<Integer> positionCaptor = ArgumentCaptor.forClass(Integer.class);
    final ArgumentCaptor<ByteArrayInputStream> byteArrayCaptor = ArgumentCaptor.forClass(ByteArrayInputStream.class);
    final ArgumentCaptor<Integer> lengthCaptor = ArgumentCaptor.forClass(Integer.class);
    doNothing().when(ps).setBinaryStream(positionCaptor.capture(), byteArrayCaptor.capture(), lengthCaptor.capture());
    TYPE_HANDLER.setParameter(ps, 1, new Byte[] { 1, 2 }, null);
    ByteArrayInputStream actualIn = byteArrayCaptor.getValue();
    assertThat(positionCaptor.getValue()).isEqualTo(1);
    assertThat(actualIn.read()).isEqualTo(1);
    assertThat(actualIn.read()).isEqualTo(2);
    assertThat(actualIn.read()).isEqualTo(-1);
    assertThat(lengthCaptor.getValue()).isEqualTo(2);
  }

  @Override
  @Test
  public void shouldGetResultFromResultSetByName() throws Exception {
    byte[] byteArray = { 1, 2 };
    when(rs.getBlob("column")).thenReturn(blob);
    when(blob.length()).thenReturn((long) byteArray.length);
    when(blob.getBytes(1, 2)).thenReturn(byteArray);
    assertThat(TYPE_HANDLER.getResult(rs, "column")).isEqualTo(new Byte[] { 1, 2 });
    verify(blob).free();

  }

  @Override
  @Test
  public void shouldGetResultNullFromResultSetByName() throws Exception {
    when(rs.getBlob("column")).thenReturn(null);
    assertThat(TYPE_HANDLER.getResult(rs, "column")).isNull();
  }

  @Override
  @Test
  public void shouldGetResultFromResultSetByPosition() throws Exception {
    byte[] byteArray = { 1, 2 };
    when(rs.getBlob(1)).thenReturn(blob);
    when(blob.length()).thenReturn((long) byteArray.length);
    when(blob.getBytes(1, 2)).thenReturn(byteArray);
    assertThat(TYPE_HANDLER.getResult(rs, 1)).isEqualTo(new Byte[] { 1, 2 });
    verify(blob).free();
  }

  @Override
  @Test
  public void shouldGetResultNullFromResultSetByPosition() throws Exception {
    when(rs.getBlob(1)).thenReturn(null);
    assertThat(TYPE_HANDLER.getResult(rs, 1)).isNull();
  }

  @Override
  @Test
  public void shouldGetResultFromCallableStatement() throws Exception {
    byte[] byteArray = { 1, 2 };
    when(cs.getBlob(1)).thenReturn(blob);
    when(blob.length()).thenReturn((long) byteArray.length);
    when(blob.getBytes(1, 2)).thenReturn(byteArray);
    assertThat(TYPE_HANDLER.getResult(cs, 1)).isEqualTo(new Byte[] { 1, 2 });
    verify(blob).free();
  }

  @Override
  @Test
  public void shouldGetResultNullFromCallableStatement() throws Exception {
    when(cs.getBlob(1)).thenReturn(null);
    assertThat(TYPE_HANDLER.getResult(cs, 1)).isNull();
  }

  @Test
  void shouldIgnoreUnsupportedFree() throws Exception {
    when(rs.getBlob("column")).thenReturn(blob);
    when(blob.length()).thenReturn(2L);
    when(blob.getBytes(1, 2)).thenReturn(new byte[] { 1, 2 });
    doThrow(new SQLFeatureNotSupportedException()).when(blob).free();
    assertThat(TYPE_HANDLER.getResult(rs, "column")).isEqualTo(new Byte[] { 1, 2 });
  }

  @Test
  void shouldPropagateFreeFailureAfterSuccessfulRead() throws Exception {
    when(rs.getBlob("column")).thenReturn(blob);
    when(blob.length()).thenReturn(2L);
    when(blob.getBytes(1, 2)).thenReturn(new byte[] { 1, 2 });
    SQLException freeFailure = new SQLException("free failed");
    doThrow(freeFailure).when(blob).free();
    ResultMapException actual = assertThrows(ResultMapException.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(freeFailure, actual.getCause());
  }

  @Test
  void shouldPreserveReadFailureWhenFreeAlsoFails() throws Exception {
    when(rs.getBlob("column")).thenReturn(blob);
    when(blob.length()).thenReturn(2L);
    SQLException readFailure = new SQLException("read failed");
    when(blob.getBytes(1, 2)).thenThrow(readFailure);
    SQLException freeFailure = new SQLException("free failed");
    doThrow(freeFailure).when(blob).free();
    ResultMapException actual = assertThrows(ResultMapException.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(readFailure, actual.getCause());
    assertSame(freeFailure, actual.getCause().getSuppressed()[0]);
  }


  @Test
  void shouldFreeResourceWhenReadFailsWithError() throws Exception {
    when(rs.getBlob("column")).thenReturn(blob);
    when(blob.length()).thenReturn(2L);
    NoClassDefFoundError readFailure = new NoClassDefFoundError("read failed");
    when(blob.getBytes(1, 2)).thenThrow(readFailure);
    NoClassDefFoundError actual = assertThrows(NoClassDefFoundError.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(readFailure, actual);
    verify(blob).free();
  }

  @Test
  void shouldPreserveReadErrorWhenFreeAlsoFails() throws Exception {
    when(rs.getBlob("column")).thenReturn(blob);
    when(blob.length()).thenReturn(2L);
    NoClassDefFoundError readFailure = new NoClassDefFoundError("read failed");
    when(blob.getBytes(1, 2)).thenThrow(readFailure);
    SQLException freeFailure = new SQLException("free failed");
    doThrow(freeFailure).when(blob).free();
    NoClassDefFoundError actual = assertThrows(NoClassDefFoundError.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(readFailure, actual);
    assertEquals(1, actual.getSuppressed().length);
    assertSame(freeFailure, actual.getSuppressed()[0]);
  }

  @Test
  void shouldPreserveReadFailureWhenFreeFailsWithRuntimeException() throws Exception {
    when(rs.getBlob("column")).thenReturn(blob);
    when(blob.length()).thenReturn(2L);
    SQLException readFailure = new SQLException("read failed");
    when(blob.getBytes(1, 2)).thenThrow(readFailure);
    RuntimeException freeFailure = new RuntimeException("free failed");
    doThrow(freeFailure).when(blob).free();
    ResultMapException actual = assertThrows(ResultMapException.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(readFailure, actual.getCause());
    assertSame(freeFailure, actual.getCause().getSuppressed()[0]);
  }

  @Test
  void shouldPreserveReadFailureWhenFreeFailsWithError() throws Exception {
    when(rs.getBlob("column")).thenReturn(blob);
    when(blob.length()).thenReturn(2L);
    SQLException readFailure = new SQLException("read failed");
    when(blob.getBytes(1, 2)).thenThrow(readFailure);
    NoClassDefFoundError freeFailure = new NoClassDefFoundError("free failed");
    doThrow(freeFailure).when(blob).free();
    ResultMapException actual = assertThrows(ResultMapException.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(readFailure, actual.getCause());
    assertSame(freeFailure, actual.getCause().getSuppressed()[0]);
  }

  @Test
  void shouldNotSelfSuppressWhenFreeFailsWithSameException() throws Exception {
    when(rs.getBlob("column")).thenReturn(blob);
    when(blob.length()).thenReturn(2L);
    SQLException failure = new SQLException("read and free failed");
    when(blob.getBytes(1, 2)).thenThrow(failure);
    doThrow(failure).when(blob).free();
    ResultMapException actual = assertThrows(ResultMapException.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(failure, actual.getCause());
    assertEquals(0, actual.getCause().getSuppressed().length);
  }

  @Test
  void shouldFreeResourceWhenReadFailsWithRuntimeException() throws Exception {
    when(rs.getBlob("column")).thenReturn(blob);
    when(blob.length()).thenReturn(2L);
    RuntimeException readFailure = new RuntimeException("read failed");
    when(blob.getBytes(1, 2)).thenThrow(readFailure);
    ResultMapException actual = assertThrows(ResultMapException.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(readFailure, actual.getCause());
    verify(blob).free();
  }

  @Test
  void shouldIgnoreUnsupportedFreeWhenReadFails() throws Exception {
    when(rs.getBlob("column")).thenReturn(blob);
    when(blob.length()).thenReturn(2L);
    SQLException readFailure = new SQLException("read failed");
    when(blob.getBytes(1, 2)).thenThrow(readFailure);
    doThrow(new SQLFeatureNotSupportedException()).when(blob).free();
    ResultMapException actual = assertThrows(ResultMapException.class, () -> TYPE_HANDLER.getResult(rs, "column"));
    assertSame(readFailure, actual.getCause());
    assertEquals(0, actual.getCause().getSuppressed().length);
  }

}
