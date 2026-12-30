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
package org.apache.ibatis.type;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.net.URI;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.apache.ibatis.domain.misc.RichType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TypeHandlerRegistryTest {

  private TypeHandlerRegistry typeHandlerRegistry;

  @BeforeEach
  void setup() {
    typeHandlerRegistry = new TypeHandlerRegistry();
  }

  @Test
  void shouldRegisterAndRetrieveTypeHandler() {
    TypeHandler<?> stringTypeHandler = typeHandlerRegistry.getTypeHandler(String.class);
    typeHandlerRegistry.register(String.class, JdbcType.LONGVARCHAR, stringTypeHandler);
    assertEquals(stringTypeHandler, typeHandlerRegistry.getTypeHandler(String.class, JdbcType.LONGVARCHAR));

    assertTrue(typeHandlerRegistry.hasTypeHandler(String.class));
    assertFalse(typeHandlerRegistry.hasTypeHandler(RichType.class));
    assertTrue(typeHandlerRegistry.hasTypeHandler(String.class, JdbcType.LONGVARCHAR));
    assertTrue(typeHandlerRegistry.hasTypeHandler(String.class, JdbcType.INTEGER));
  }

  @Test
  void shouldPreserveClassRegistrationMethodDescriptor() throws Exception {
    TypeHandler<?> handler = new StringTypeHandler();
    // Look up the exact descriptor used by clients compiled against 3.5.x.
    TypeHandlerRegistry.class.getMethod("register", Class.class, JdbcType.class, TypeHandler.class)
        .invoke(typeHandlerRegistry, String.class, JdbcType.VARCHAR, handler);
    assertSame(handler, typeHandlerRegistry.getTypeHandler(String.class, JdbcType.VARCHAR));
  }

  @Test
  @SuppressWarnings("removal")
  void shouldRegisterClassWithWildcardHandlerAndNullJdbcType() {
    Class<?> javaType = String.class;
    TypeHandler<?> handler = new StringTypeHandler();
    typeHandlerRegistry.register(javaType, null, handler);
    assertSame(handler, typeHandlerRegistry.getTypeHandler(javaType, null));
    TypeHandlerRegistry nullTypeRegistry = new TypeHandlerRegistry();
    StringTypeHandler nullTypeHandler = new StringTypeHandler();
    assertFalse(nullTypeRegistry.getTypeHandlers().stream().anyMatch(registered -> registered == nullTypeHandler));
    nullTypeRegistry.register((Class<?>) null, null, nullTypeHandler);
    assertTrue(nullTypeRegistry.getTypeHandlers().stream().anyMatch(registered -> registered == nullTypeHandler));
  }

  @Test
  void shouldKeepTypeRegistrationOverload() {
    Type javaType = new TypeReference<List<String>>() {
    }.getRawType();
    TypeHandler<?> handler = new ObjectTypeHandler();
    typeHandlerRegistry.register(javaType, JdbcType.VARCHAR, handler);
    assertSame(handler, typeHandlerRegistry.getTypeHandler(javaType, JdbcType.VARCHAR));
  }

  @Test
  void shouldRegisterAndRetrieveComplexTypeHandler() {
    TypeHandler<List<URI>> fakeHandler = new TypeHandler<>() {

      @Override
      public void setParameter(PreparedStatement ps, int i, List<URI> parameter, JdbcType jdbcType) {
        // do nothing, fake method
      }

      @Override
      public List<URI> getResult(CallableStatement cs, int columnIndex) {
        // do nothing, fake method
        return null;
      }

      @Override
      public List<URI> getResult(ResultSet rs, int columnIndex) {
        // do nothing, fake method
        return null;
      }

      @Override
      public List<URI> getResult(ResultSet rs, String columnName) {
        // do nothing, fake method
        return null;
      }

    };

    TypeReference<List<URI>> type = new TypeReference<>() {
    };

    typeHandlerRegistry.register(type, fakeHandler);
    assertSame(fakeHandler, typeHandlerRegistry.getTypeHandler(type));
  }

  @Test
  void shouldAutoRegisterAndRetrieveComplexTypeHandler() {
    TypeHandler<List<URI>> fakeHandler = new BaseTypeHandler<>() {

      @Override
      public void setNonNullParameter(PreparedStatement ps, int i, List<URI> parameter, JdbcType jdbcType) {
        // do nothing, fake method
      }

      @Override
      public List<URI> getNullableResult(ResultSet rs, String columnName) {
        // do nothing, fake method
        return null;
      }

      @Override
      public List<URI> getNullableResult(ResultSet rs, int columnIndex) {
        // do nothing, fake method
        return null;
      }

      @Override
      public List<URI> getNullableResult(CallableStatement cs, int columnIndex) {
        // do nothing, fake method
        return null;
      }

    };

    typeHandlerRegistry.register(fakeHandler);

    assertSame(fakeHandler, typeHandlerRegistry.getTypeHandler(new TypeReference<List<URI>>() {
    }));
  }

  @Test
  void shouldBindHandlersToWrappersAndPrimitivesIndividually() {
    typeHandlerRegistry.register(Integer.class, DateTypeHandler.class);
    assertSame(IntegerTypeHandler.class, typeHandlerRegistry.getTypeHandler(int.class).getClass());
    typeHandlerRegistry.register(Integer.class, IntegerTypeHandler.class);
    typeHandlerRegistry.register(int.class, DateTypeHandler.class);
    assertSame(IntegerTypeHandler.class, typeHandlerRegistry.getTypeHandler(Integer.class).getClass());
    typeHandlerRegistry.register(Integer.class, IntegerTypeHandler.class);
  }

  @Test
  void shouldReturnHandlerForSuperclassIfRegistered() {
    class MyDate extends Date {
      private static final long serialVersionUID = 1L;
    }
    assertEquals(DateTypeHandler.class, typeHandlerRegistry.getTypeHandler(MyDate.class).getClass());
  }

  @Test
  void shouldReturnHandlerForSuperSuperclassIfRegistered() {
    class MyDate1 extends Date {
      private static final long serialVersionUID = 1L;
    }
    class MyDate2 extends MyDate1 {
      private static final long serialVersionUID = 1L;
    }
    assertEquals(DateTypeHandler.class, typeHandlerRegistry.getTypeHandler(MyDate2.class).getClass());
  }

  @Test
  void shouldNotReplaceSuperclassHandlerWhenRegisteringHandlerForSubclass() {
    class MyDate extends Date {
      private static final long serialVersionUID = 1L;
    }

    // Resolving a handler for the subclass inherits the handler map registered for java.util.Date.
    assertSame(DateOnlyTypeHandler.INSTANCE, typeHandlerRegistry.getTypeHandler(MyDate.class, JdbcType.DATE));

    NoopTypeHandler<MyDate> myDateTypeHandler = new NoopTypeHandler<>();
    typeHandlerRegistry.register((Type) MyDate.class, JdbcType.DATE, myDateTypeHandler);

    assertSame(myDateTypeHandler, typeHandlerRegistry.getTypeHandler(MyDate.class, JdbcType.DATE));
    // JDBC types that are not overridden for the subclass are still inherited.
    assertSame(TimeOnlyTypeHandler.INSTANCE, typeHandlerRegistry.getTypeHandler(MyDate.class, JdbcType.TIME));
    assertSame(DateTypeHandler.INSTANCE, typeHandlerRegistry.getTypeHandler(MyDate.class));
    // Registering a handler for the subclass must not replace any mapping registered for the superclass.
    assertSame(DateOnlyTypeHandler.INSTANCE, typeHandlerRegistry.getTypeHandler(Date.class, JdbcType.DATE));
    assertSame(TimeOnlyTypeHandler.INSTANCE, typeHandlerRegistry.getTypeHandler(Date.class, JdbcType.TIME));
    assertSame(DateTypeHandler.INSTANCE, typeHandlerRegistry.getTypeHandler(Date.class));
  }

  @Test
  void shouldNotReplaceHandlersOfSubclassSiblings() {
    class MyDate extends Date {
      private static final long serialVersionUID = 1L;
    }
    class MyDateSibling extends Date {
      private static final long serialVersionUID = 1L;
    }

    // Both subclasses are resolved before a handler is registered for one of them.
    assertSame(DateOnlyTypeHandler.INSTANCE, typeHandlerRegistry.getTypeHandler(MyDate.class, JdbcType.DATE));
    assertSame(DateOnlyTypeHandler.INSTANCE, typeHandlerRegistry.getTypeHandler(MyDateSibling.class, JdbcType.DATE));

    NoopTypeHandler<MyDate> myDateTypeHandler = new NoopTypeHandler<>();
    typeHandlerRegistry.register((Type) MyDate.class, JdbcType.DATE, myDateTypeHandler);

    assertSame(myDateTypeHandler, typeHandlerRegistry.getTypeHandler(MyDate.class, JdbcType.DATE));
    assertSame(DateOnlyTypeHandler.INSTANCE, typeHandlerRegistry.getTypeHandler(MyDateSibling.class, JdbcType.DATE));
    assertSame(DateOnlyTypeHandler.INSTANCE, typeHandlerRegistry.getTypeHandler(Date.class, JdbcType.DATE));
  }

  @Test
  void shouldNotReplaceSuperclassHandlerWhenHandlerForSubclassIsRegisteredFirst() {
    class MyDate extends Date {
      private static final long serialVersionUID = 1L;
    }

    // Without a preceding lookup, the handler for the subclass is registered in its own map.
    NoopTypeHandler<MyDate> myDateTypeHandler = new NoopTypeHandler<>();
    typeHandlerRegistry.register((Type) MyDate.class, JdbcType.DATE, myDateTypeHandler);

    assertSame(myDateTypeHandler, typeHandlerRegistry.getTypeHandler(MyDate.class, JdbcType.DATE));
    assertSame(DateOnlyTypeHandler.INSTANCE, typeHandlerRegistry.getTypeHandler(Date.class, JdbcType.DATE));
  }

  static class NoopTypeHandler<T> extends BaseTypeHandler<T> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, T parameter, JdbcType jdbcType) throws SQLException {
      // do nothing, fake method
    }

    @Override
    public T getNullableResult(ResultSet rs, String columnName) throws SQLException {
      // do nothing, fake method
      return null;
    }

    @Override
    public T getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
      // do nothing, fake method
      return null;
    }

    @Override
    public T getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
      // do nothing, fake method
      return null;
    }
  }

  interface SomeInterface {
  }

  interface ExtendingSomeInterface extends SomeInterface {
  }

  interface NoTypeHandlerInterface {
  }

  enum SomeEnum implements SomeInterface {
  }

  enum ExtendingSomeEnum implements ExtendingSomeInterface {
  }

  enum ImplementingMultiInterfaceSomeEnum implements NoTypeHandlerInterface, ExtendingSomeInterface {
  }

  enum NoTypeHandlerInterfaceEnum implements NoTypeHandlerInterface {
  }

  class SomeClass implements SomeInterface {
  }

  @MappedTypes(SomeInterface.class)
  public static class SomeInterfaceTypeHandler<E extends Enum<E> & SomeInterface> extends BaseTypeHandler<E> {
    public SomeInterfaceTypeHandler(Type type) {
      super();
    }

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, E parameter, JdbcType jdbcType) throws SQLException {
    }

    @Override
    public E getNullableResult(ResultSet rs, String columnName) throws SQLException {
      return null;
    }

    @Override
    public E getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
      return null;
    }

    @Override
    public E getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
      return null;
    }
  }

  @Test
  void demoTypeHandlerForSuperInterface() {
    typeHandlerRegistry.register(SomeInterfaceTypeHandler.class);
    // Since 3.6.x, registering type handler against super interface works for non-enum classes as well.
    assertSame(SomeInterfaceTypeHandler.class, typeHandlerRegistry.getTypeHandler(SomeClass.class).getClass());
    assertSame(EnumTypeHandler.class, typeHandlerRegistry.getTypeHandler(NoTypeHandlerInterfaceEnum.class).getClass(),
        "When type handler for interface is not exist, apply default enum type handler.");
    assertSame(SomeInterfaceTypeHandler.class, typeHandlerRegistry.getTypeHandler(SomeEnum.class).getClass());
    assertSame(SomeInterfaceTypeHandler.class, typeHandlerRegistry.getTypeHandler(ExtendingSomeEnum.class).getClass());
    assertSame(SomeInterfaceTypeHandler.class,
        typeHandlerRegistry.getTypeHandler(ImplementingMultiInterfaceSomeEnum.class).getClass());
  }

  @Test
  void shouldRegisterReplaceNullMap() {
    class Address {
    }
    assertFalse(typeHandlerRegistry.hasTypeHandler(Address.class));
    typeHandlerRegistry.register(Address.class, StringTypeHandler.class);
    assertTrue(typeHandlerRegistry.hasTypeHandler(Address.class));
  }

  enum TestEnum {
    ONE, TWO
  }

  @Test
  void shouldAutoRegisterEnumTypeInMultiThreadEnvironment() throws Exception {
    // gh-1820
    ExecutorService executorService = Executors.newCachedThreadPool();
    try {
      for (int iteration = 0; iteration < 2000; iteration++) {
        TypeHandlerRegistry typeHandlerRegistry = new TypeHandlerRegistry();
        List<Future<Boolean>> taskResults = IntStream.range(0, 2)
            .mapToObj(taskIndex -> executorService
                .submit(() -> typeHandlerRegistry.hasTypeHandler(TestEnum.class, JdbcType.VARCHAR)))
            .collect(Collectors.toList());
        for (Future<Boolean> future : taskResults) {
          assertTrue(future.get(), "false is returned at round " + iteration);
        }
      }
    } finally {
      executorService.shutdownNow();
    }
  }

  /**
   * Enum with an abstract method, causing each constant to produce a subclass.
   * <p>
   * In Java, those subclasses report isAnonymousClass() == true.
   * <p>
   * In Kotlin the equivalent reports isAnonymousClass() == false
   * <p>
   * but isEnum() == false, which is the case this fix targets.
   */
  enum EnumWithAbstractMethod {
    CONSTANT_A {
      @Override
      public String value() {
        return "a";
      }
    },
    CONSTANT_B {
      @Override
      public String value() {
        return "b";
      }
    };

    public abstract String value();
  }

  @Test
  void shouldResolveTypeHandlerForEnumConstantWithAbstractBody() {
    // CONSTANT_A.getClass() is a subclass of EnumWithAbstractMethod.
    // isAnonymousClass() == true in Java; the Kotlin equivalent returns false but isEnum() == false.
    // Both cases must resolve to the handler registered for the base enum type.
    Class<?> constantClass = EnumWithAbstractMethod.CONSTANT_A.getClass();
    assertFalse(constantClass.isEnum(), "Enum constant with anonymous body should not report isEnum() == true");

    TypeHandler<?> handler = typeHandlerRegistry.getTypeHandler(constantClass, JdbcType.VARCHAR);
    assertSame(EnumTypeHandler.class, handler.getClass(),
        "TypeHandler for enum constant with abstract body must resolve to the base enum handler");
  }

  /**
   * Looking up a constant by its runtime class must not replace the enum's registered handlers (#4007).
   */
  @Test
  void shouldPreserveRegisteredHandlersForEnumConstantWithAbstractBody() {
    // 1. Register a fallback and a JDBC-specific override for the same enum.
    TypeHandler<?> customHandler = new NoopTypeHandler<EnumWithAbstractMethod>();
    TypeHandler<?> varcharHandler = new NoopTypeHandler<EnumWithAbstractMethod>();
    typeHandlerRegistry.register(EnumWithAbstractMethod.class, customHandler);
    typeHandlerRegistry.register((Type) EnumWithAbstractMethod.class, JdbcType.VARCHAR, varcharHandler);

    // 2. Resolve a map value by runtime class, then a bean property by declared type.
    Class<?> constantClass = EnumWithAbstractMethod.CONSTANT_A.getClass();
    assertSame(customHandler, typeHandlerRegistry.getTypeHandler(constantClass));
    assertSame(customHandler, typeHandlerRegistry.getTypeHandler(EnumWithAbstractMethod.class));
    assertSame(varcharHandler, typeHandlerRegistry.getTypeHandler(constantClass, JdbcType.VARCHAR));
  }

  /**
   * A handler registered by class needs the declaring enum, not the constant subclass, in its constructor.
   */
  @Test
  void shouldConstructHandlerForDeclaringEnumOfConstant() {
    // 1. Defer construction until the first lookup.
    typeHandlerRegistry.register(EnumWithAbstractMethod.class, EnumOrdinalTypeHandler.class);

    // 2. Start with the constant so the enum handler is not already cached.
    TypeHandler<?> constantHandler = typeHandlerRegistry.getTypeHandler(EnumWithAbstractMethod.CONSTANT_A.getClass());
    assertSame(EnumOrdinalTypeHandler.class, constantHandler.getClass());
    assertSame(constantHandler, typeHandlerRegistry.getTypeHandler(EnumWithAbstractMethod.class));
  }

  public static class TestHandlerBase<E> implements TypeHandler<E> {
    // @formatter:off
    public void setParameter(PreparedStatement ps, int i, E parameter, JdbcType jdbcType) throws SQLException {}
    public E getResult(ResultSet rs, String columnName) throws SQLException {return null;}
    public E getResult(ResultSet rs, int columnIndex) throws SQLException { return null; }
    public E getResult(CallableStatement cs, int columnIndex) throws SQLException { return null; }
    // @formatter:on
  }

  public static class TypeTestTypeHandler extends TestHandlerBase<Object> {
    // @formatter:off
    private final Type type;
    public TypeTestTypeHandler(Type type) { super(); this.type = type; }
    public Type getType() { return type; }
    // @formatter:on
  }

  @Test
  void shouldSmartHandlerMatchSameParameterizedType() throws Exception {
    TypeHandlerRegistry registry = new TypeHandlerRegistry();
    registry.register(new TypeReference<List<Integer>>() {
    }.getRawType(), TypeTestTypeHandler.class);
    TypeHandler<?> result = registry.getTypeHandler(new TypeReference<List<Integer>>() {
    }.getRawType(), JdbcType.INTEGER);
    assertTrue(result instanceof TypeTestTypeHandler);
    TypeTestTypeHandler handler = (TypeTestTypeHandler) result;
    Type type = handler.getType();
    assertTrue(type instanceof ParameterizedType);
    ParameterizedType parameterizedType = (ParameterizedType) type;
    assertEquals(List.class, parameterizedType.getRawType());
    assertEquals(Integer.class, parameterizedType.getActualTypeArguments()[0]);
  }

  @Test
  void shouldSmartHandlerMatchSameRawType() throws Exception {
    TypeHandlerRegistry registry = new TypeHandlerRegistry();
    registry.register(new TypeReference<List<String>>() {
    }.getRawType(), TypeTestTypeHandler.class);
    TypeHandler<?> result = registry.getTypeHandler(new TypeReference<List<Integer>>() {
    }.getRawType(), JdbcType.INTEGER);
    assertTrue(result instanceof TypeTestTypeHandler);
    TypeTestTypeHandler handler = (TypeTestTypeHandler) result;
    Type type = handler.getType();
    assertTrue(type instanceof ParameterizedType);
    ParameterizedType parameterizedType = (ParameterizedType) type;
    assertEquals(List.class, parameterizedType.getRawType());
    assertEquals(Integer.class, parameterizedType.getActualTypeArguments()[0]);
  }
}
