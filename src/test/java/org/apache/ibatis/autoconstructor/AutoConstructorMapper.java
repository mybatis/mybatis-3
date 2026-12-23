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
package org.apache.ibatis.autoconstructor;

import java.util.List;

import org.apache.ibatis.annotations.Select;

public interface AutoConstructorMapper {
  @Select("SELECT * FROM subject WHERE id = #{id}")
  PrimitiveSubject getSubject(final int id);

  @Select("SELECT * FROM subject")
  List<PrimitiveSubject> getSubjects();

  @Select("SELECT * FROM subject")
  List<AnnotatedSubject> getAnnotatedSubjects();

  @Select("SELECT * FROM subject")
  List<BadAnnotatedSubject> getBadAnnotatedSubjects();

  @Select("SELECT * FROM subject")
  List<BadSubject> getBadSubjects();

  @Select("SELECT * FROM extensive_subject")
  List<ExtensiveSubject> getExtensiveSubjects();

  @Select("SELECT a.id, a.name, b.id, b.name FROM subject a JOIN subject b ON b.name = 'c' WHERE a.name = 'a'")
  SubjectPair getSubjectPair();

  @Select("SELECT s.id, e.aString AS id FROM subject s JOIN extensive_subject e ON e.aByte = 3 WHERE s.name = 'a'")
  UntypedPair getUntypedPair();

  @Select("SELECT a.id, a.name, b.id AS \"id\" FROM subject a JOIN subject b ON b.name = 'c' WHERE a.name = 'a'")
  RepeatedIdSubject getRepeatedIdSubject();

  @Select("SELECT a.id, a.name, b.id FROM subject a JOIN subject b ON b.name = 'c' WHERE a.name = 'a'")
  ExtraIdSubject getExtraIdSubject();
}
