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
package org.apache.ibatis.reflection;

import java.lang.annotation.Annotation;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.binding.MapperMethod.ParamMap;
import org.apache.ibatis.reflection.property.PropertyTokenizer;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;

public class ParamNameResolver {

  public static final String GENERIC_NAME_PREFIX = "param";

  public static final String[] GENERIC_NAME_CACHE = new String[10];

  static {
    for (int i = 0; i < 10; i++) {
      GENERIC_NAME_CACHE[i] = GENERIC_NAME_PREFIX + (i + 1);
    }
  }

  private final boolean useActualParamName;

  /**
   * Indices of method parameters excluding special parameters (i.e. {@link RowBounds} or {@link ResultHandler}).
   * <ul>
   * <li>aMethod(@Param("M") int a, @Param("N") int b) -&gt; [0, 1]</li>
   * <li>aMethod(int a, int b) -&gt; [0, 1]</li>
   * <li>aMethod(int a, RowBounds rb, int b) -&gt; [0, 2]</li>
   * </ul>
   */
  private final List<Integer> paramIndices;
  /**
   * Names of method parameters excluding special parameters (i.e. {@link RowBounds} or {@link ResultHandler}).<br>
   * The name is obtained from {@link Param} annotation if specified.<br>
   * When {@link Param} annotation is not specified and the {@code useActualParamName} is enabled (default), the
   * parameter name is obtained from the class file. If {@code -parameters} compiler flag is on, it will be the actual
   * parameter name; otherwise, it will be 'argX' where X is the index.<br>
   * If {@code useActualParamName} is disabled, the index number is used as the name. Note that this index could be
   * different from the actual index when the method has special parameters.
   * <ul>
   * <li>aMethod(@Param("M") int a, @Param("N") int b) -&gt; ["M", "N"]</li>
   * <li>aMethod(int a, int b) -&gt; ["a", "b"], ["arg0", "arg1"] or ["0", "1"]</li>
   * <li>aMethod(int a, RowBounds rb, int b) -&gt; ["a", "b"], ["arg0", "arg2"] or ["0", "1"]</li>
   * </ul>
   */
  private final List<String> paramNames;

  private final Map<String, Type> typeMap = new HashMap<>();

  private boolean hasParamAnnotation;
  private boolean useParamMap;

  public ParamNameResolver(Configuration config, Method method, Class<?> mapperClass) {
    this.useActualParamName = config.isUseActualParamName();
    final Class<?>[] paramTypes = method.getParameterTypes();
    final Annotation[][] paramAnnotations = method.getParameterAnnotations();
    final SortedMap<Integer, String> map = new TreeMap<>();
    Type[] actualParamTypes = TypeParameterResolver.resolveParamTypes(method, mapperClass);
    int paramCount = paramAnnotations.length;
    // get names from @Param annotations
    for (int paramIndex = 0; paramIndex < paramCount; paramIndex++) {
      if (isSpecialParameter(paramTypes[paramIndex])) {
        // skip special parameters
        continue;
      }
      String name = null;
      for (Annotation annotation : paramAnnotations[paramIndex]) {
        if (annotation instanceof Param) {
          hasParamAnnotation = true;
          useParamMap = true;
          name = ((Param) annotation).value();
          break;
        }
      }
      if (name == null) {
        // @Param was not specified.
        if (useActualParamName) {
          name = getActualParamName(method, paramIndex);
        }
        if (name == null) {
          // use the parameter index as the name ("0", "1", ...)
          // gcode issue #71
          name = String.valueOf(map.size());
        }
      }
      map.put(paramIndex, name);
      typeMap.put(name, actualParamTypes[paramIndex]);
    }

    paramIndices = List.copyOf(map.keySet());
    paramNames = List.copyOf(map.values());

    if (paramNames.size() > 1) {
      useParamMap = true;
    }
    if (paramNames.size() == 1) {
      Type soleParamType = actualParamTypes[paramIndices.get(0)];
      if (soleParamType instanceof GenericArrayType) {
        typeMap.put("array", soleParamType);
      } else {
        Class<?> soleParamClass = null;
        if (soleParamType instanceof ParameterizedType) {
          soleParamClass = (Class<?>) ((ParameterizedType) soleParamType).getRawType();
        } else if (soleParamType instanceof Class) {
          soleParamClass = (Class<?>) soleParamType;
        }
        if (Collection.class.isAssignableFrom(soleParamClass)) {
          typeMap.put("collection", soleParamType);
          if (List.class.isAssignableFrom(soleParamClass)) {
            typeMap.put("list", soleParamType);
          }
        }
      }
    }
  }

  private String getActualParamName(Method method, int paramIndex) {
    return ParamNameUtil.getParamNames(method).get(paramIndex);
  }

  private static boolean isSpecialParameter(Class<?> clazz) {
    return RowBounds.class.isAssignableFrom(clazz) || ResultHandler.class.isAssignableFrom(clazz);
  }

  /**
   * Returns parameter names referenced by SQL providers.
   *
   * @return the names
   */
  public String[] getNames() {
    return paramNames.toArray(new String[0]);
  }

  /**
   * A single non-special parameter is returned without a name. Multiple parameters are named using the naming rule. In
   * addition to the default names, this method also adds the generic names (param1, param2, ...).
   *
   * @param args
   *          the args
   *
   * @return the named params
   */
  public Object getNamedParams(Object[] args) {
    final int paramCount = paramNames.size();
    if (args == null || paramCount == 0) {
      return null;
    }
    if (!hasParamAnnotation && paramCount == 1) {
      Object value = args[paramIndices.get(0)];
      return wrapToMapIfCollection(value, useActualParamName ? paramNames.get(0) : null);
    } else {
      final Map<String, Object> param = new ParamMap<>();
      int num = 0;
      for (int i = 0; i < paramNames.size(); i++) {
        Integer idx = paramIndices.get(i);
        param.put(paramNames.get(i), args[idx]);
        // add generic param names (param1, param2, ...)
        final String genericParamName = num < 10 ? GENERIC_NAME_CACHE[num] : GENERIC_NAME_PREFIX + (num + 1);
        // ensure not to overwrite parameter named with @Param
        if (!paramNames.contains(genericParamName)) {
          param.put(genericParamName, args[idx]);
        }
        num++;
      }
      return param;
    }
  }

  public Type getType(String name) {
    PropertyTokenizer propertyTokenizer = new PropertyTokenizer(name);
    String unindexed = propertyTokenizer.getName();
    Type type = typeMap.get(unindexed);

    if (type == null && unindexed.startsWith(GENERIC_NAME_PREFIX)) {
      try {
        Integer paramIndex = Integer.valueOf(unindexed.substring(GENERIC_NAME_PREFIX.length())) - 1;
        unindexed = paramNames.get(paramIndex);
        if (unindexed != null) {
          type = typeMap.get(unindexed);
        }
      } catch (NumberFormatException e) {
        // user mistake
      }
    }

    if (propertyTokenizer.getIndex() != null) {
      if (type instanceof ParameterizedType) {
        ParameterizedType parameterizedType = (ParameterizedType) type;
        Type[] typeArgs = parameterizedType.getActualTypeArguments();
        Class<?> rawType = (Class<?>) parameterizedType.getRawType();
        if (Map.class.isAssignableFrom(rawType) && typeArgs.length > 1) {
          // Indexed access on a map refers to a value, not a key.
          return resolveWildcard(typeArgs[1]);
        }
        return resolveWildcard(typeArgs[0]);
      } else if (type instanceof GenericArrayType) {
        return ((GenericArrayType) type).getGenericComponentType();
      } else if (type instanceof Class && ((Class<?>) type).isArray()) {
        return ((Class<?>) type).getComponentType();
      }
    }
    return type;
  }

  private static Type resolveWildcard(Type type) {
    // An element of List<? extends Foo> is a Foo.
    return type instanceof WildcardType ? ((WildcardType) type).getUpperBounds()[0] : type;
  }

  /**
   * Wrap to a {@link ParamMap} if object is {@link Collection} or array.
   *
   * @param object
   *          a parameter object
   * @param actualParamName
   *          an actual parameter name (If specify a name, set an object to {@link ParamMap} with specified name)
   *
   * @return a {@link ParamMap}
   *
   * @since 3.5.5
   */
  public static Object wrapToMapIfCollection(Object object, String actualParamName) {
    if (object instanceof Collection) {
      ParamMap<Object> map = new ParamMap<>();
      map.put("collection", object);
      if (object instanceof List) {
        map.put("list", object);
      }
      Optional.ofNullable(actualParamName).ifPresent(name -> map.put(name, object));
      return map;
    }
    if (object != null && object.getClass().isArray()) {
      ParamMap<Object> map = new ParamMap<>();
      map.put("array", object);
      Optional.ofNullable(actualParamName).ifPresent(name -> map.put(name, object));
      return map;
    }
    return object;
  }

  public boolean isUseParamMap() {
    return useParamMap;
  }
}
