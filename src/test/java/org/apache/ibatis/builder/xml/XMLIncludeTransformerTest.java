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
package org.apache.ibatis.builder.xml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.apache.ibatis.builder.BuilderException;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.parsing.XNode;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

class XMLIncludeTransformerTest {

  private Document newDocument() throws ParserConfigurationException {
    return DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
  }

  private Element sqlFragment(Document document, String... refids) {
    Element sql = document.createElement("sql");
    for (String refid : refids) {
      Element include = document.createElement("include");
      include.setAttribute("refid", refid);
      sql.appendChild(include);
    }
    return sql;
  }

  private XMLIncludeTransformer transformer(Configuration configuration) {
    MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "test");
    assistant.setCurrentNamespace("test");
    return new XMLIncludeTransformer(configuration, assistant);
  }

  private Element statementIncluding(Document document, String refid) {
    Element select = document.createElement("select");
    Element include = document.createElement("include");
    include.setAttribute("refid", refid);
    select.appendChild(include);
    document.appendChild(select);
    return select;
  }

  @Test
  void shouldThrowBuilderExceptionForSelfInclude() throws Exception {
    Configuration configuration = new Configuration();
    Document document = newDocument();
    configuration.getSqlFragments().put("test.a", new XNode(null, sqlFragment(document, "a"), null));

    BuilderException e = assertThrows(BuilderException.class,
        () -> transformer(configuration).applyIncludes(statementIncluding(document, "a")));
    assertTrue(e.getMessage().contains("Circular <include> reference detected: test.a -> test.a"));
  }

  @Test
  void shouldThrowBuilderExceptionForMutualInclude() throws Exception {
    Configuration configuration = new Configuration();
    Document document = newDocument();
    configuration.getSqlFragments().put("test.a", new XNode(null, sqlFragment(document, "b"), null));
    configuration.getSqlFragments().put("test.b", new XNode(null, sqlFragment(document, "a"), null));

    BuilderException e = assertThrows(BuilderException.class,
        () -> transformer(configuration).applyIncludes(statementIncluding(document, "a")));
    assertTrue(e.getMessage().contains("Circular <include> reference detected: test.a -> test.b -> test.a"));
  }

  @Test
  void shouldAllowIncludingTheSameFragmentTwice() throws Exception {
    Configuration configuration = new Configuration();
    Document document = newDocument();
    Element fragment = document.createElement("sql");
    fragment.setTextContent("id");
    configuration.getSqlFragments().put("test.cols", new XNode(null, fragment, null));
    Element select = document.createElement("select");
    for (int i = 0; i < 2; i++) {
      Element include = document.createElement("include");
      include.setAttribute("refid", "cols");
      select.appendChild(include);
    }
    document.appendChild(select);

    transformer(configuration).applyIncludes(select);

    assertEquals("idid", select.getTextContent());
  }
}
