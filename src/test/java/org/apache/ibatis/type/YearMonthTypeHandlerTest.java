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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.YearMonth;

import org.apache.ibatis.executor.result.ResultMapException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Björn Raupach
 */
class YearMonthTypeHandlerTest extends BaseTypeHandlerTest {

  private static final TypeHandler<YearMonth> TYPE_HANDLER = new YearMonthTypeHandler();
  private static final YearMonth INSTANT = YearMonth.now();

  @Override
  @Test
  public void shouldSetParameter() throws Exception {
    TYPE_HANDLER.setParameter(ps, 1, INSTANT, null);
    verify(ps).setString(1, INSTANT.toString());
  }

  @Override
  @Test
  public void shouldGetResultFromResultSetByName() throws Exception {
    when(rs.getString("column")).thenReturn(INSTANT.toString());
    assertEquals(INSTANT, TYPE_HANDLER.getResult(rs, "column"));
    verify(rs, never()).wasNull();
  }

  @Override
  @Test
  public void shouldGetResultNullFromResultSetByName() throws Exception {
    assertNull(TYPE_HANDLER.getResult(rs, "column"));
    verify(rs, never()).wasNull();
  }

  @Override
  @Test
  public void shouldGetResultFromResultSetByPosition() throws Exception {
    when(rs.getString(1)).thenReturn(INSTANT.toString());
    assertEquals(INSTANT, TYPE_HANDLER.getResult(rs, 1));
    verify(rs, never()).wasNull();
  }

  @Override
  @Test
  public void shouldGetResultNullFromResultSetByPosition() throws Exception {
    assertNull(TYPE_HANDLER.getResult(rs, 1));
    verify(rs, never()).wasNull();
  }

  @Override
  @Test
  public void shouldGetResultFromCallableStatement() throws Exception {
    when(cs.getString(1)).thenReturn(INSTANT.toString());
    assertEquals(INSTANT, TYPE_HANDLER.getResult(cs, 1));
    verify(cs, never()).wasNull();
  }

  @Override
  @Test
  public void shouldGetResultNullFromCallableStatement() throws Exception {
    assertNull(TYPE_HANDLER.getResult(cs, 1));
    verify(cs, never()).wasNull();
  }

  @ParameterizedTest
  @ValueSource(ints = { -10000, 1, 9999, 10000, 999999999 })
  void shouldReadStoredYearMonth(int year) throws Exception {
    YearMonth value = YearMonth.of(year, 12);
    TYPE_HANDLER.setParameter(ps, 1, value, null);
    verify(ps).setString(1, value.toString());
    when(rs.getString(1)).thenReturn(value.toString());
    assertEquals(value, TYPE_HANDLER.getResult(rs, 1));
  }

  @Test
  void shouldStillReadExplicitlySignedYear() throws Exception {
    when(cs.getString(1)).thenReturn("+10000-01");
    assertEquals(YearMonth.of(10000, 1), TYPE_HANDLER.getResult(cs, 1));
  }

  @ParameterizedTest
  @ValueSource(strings = { "10000-13", "00001-01" })
  void shouldRejectInvalidYearMonth(String value) throws Exception {
    when(rs.getString("column")).thenReturn(value);
    assertThrows(ResultMapException.class, () -> TYPE_HANDLER.getResult(rs, "column"));
  }

}
