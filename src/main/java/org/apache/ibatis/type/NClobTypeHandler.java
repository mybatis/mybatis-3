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
package org.apache.ibatis.type;

import java.io.StringReader;
import java.sql.CallableStatement;
import java.sql.NClob;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;

/**
 * @author Clinton Begin
 */
public class NClobTypeHandler extends BaseTypeHandler<String> {
  public static final NClobTypeHandler INSTANCE = new NClobTypeHandler();

  @Override
  public void setNonNullParameter(PreparedStatement ps, int i, String parameter, JdbcType jdbcType)
      throws SQLException {
    StringReader reader = new StringReader(parameter);
    ps.setNCharacterStream(i, reader, parameter.length());
  }

  @Override
  public String getNullableResult(ResultSet rs, String columnName) throws SQLException {
    NClob nclob = rs.getNClob(columnName);
    return toString(nclob);
  }

  @Override
  public String getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
    NClob nclob = rs.getNClob(columnIndex);
    return toString(nclob);
  }

  @Override
  public String getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
    NClob nclob = cs.getNClob(columnIndex);
    return toString(nclob);
  }

  private String toString(NClob nclob) throws SQLException {
    if (nclob == null) {
      return null;
    }
    String value;
    try {
      value = nclob.getSubString(1, (int) nclob.length());
    } catch (SQLException | RuntimeException | Error e) {
      freeAfterFailure(nclob, e);
      throw e;
    }
    free(nclob);
    return value;
  }

  private void free(NClob nclob) throws SQLException {
    try {
      nclob.free();
    } catch (SQLFeatureNotSupportedException ignored) {
      // Some JDBC drivers do not support freeing LOBs.
    }
  }

  private void freeAfterFailure(NClob nclob, Throwable failure) {
    try {
      free(nclob);
    } catch (SQLException | RuntimeException | Error e) {
      if (e != failure) {
        failure.addSuppressed(e);
      }
    }
  }

}
