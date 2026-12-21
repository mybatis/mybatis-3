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
package org.apache.ibatis.submitted.null_conversion_type_handler;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.TypeHandler;

/**
 * Handler for a parameterized parameter (e.g. {@code @Param("bloodTypes") List<BloodType>}). It also converts a
 * {@code null} parameter, so the handler must be resolved from the declared parameter type.
 */
public class BloodTypeListHandler implements TypeHandler<List<BloodType>> {

  @Override
  public void setParameter(PreparedStatement ps, int i, List<BloodType> parameter, JdbcType jdbcType)
      throws SQLException {
    if (parameter == null) {
      ps.setInt(i, BloodType.UNKNOWN.getValue());
    } else {
      ps.setInt(i, parameter.get(0).getValue());
    }
  }

  @Override
  public List<BloodType> getResult(ResultSet rs, String columnName) throws SQLException {
    throw new UnsupportedOperationException();
  }

  @Override
  public List<BloodType> getResult(ResultSet rs, int columnIndex) throws SQLException {
    throw new UnsupportedOperationException();
  }

  @Override
  public List<BloodType> getResult(CallableStatement cs, int columnIndex) throws SQLException {
    throw new UnsupportedOperationException();
  }
}
