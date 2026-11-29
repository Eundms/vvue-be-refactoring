package com.exciting.vvue.common.persistence;

import java.sql.Types;
import org.hibernate.type.descriptor.jdbc.LocalDateJdbcType;

/** Bind LocalDate directly while retaining SQL DATE semantics for calendar queries. */
public class CalendarDateJdbcType extends LocalDateJdbcType {
  @Override
  public int getJdbcTypeCode() {
    return Types.DATE;
  }
}
