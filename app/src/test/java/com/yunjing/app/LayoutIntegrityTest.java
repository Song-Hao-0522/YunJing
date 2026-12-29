package com.yunjing.app;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.view.View;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.lang.reflect.Constructor;
import java.nio.file.Files;

import javax.xml.parsers.DocumentBuilderFactory;

public class LayoutIntegrityTest {

    @Test
    public void allCustomViewTagsExistAndHaveContextAttrsConstructor() throws Exception {
        File resDir = new File("src/main/res");
        File layoutDir = new File(resDir, "layout");
        File[] files = layoutDir.listFiles((d, name) -> name.endsWith(".xml"));
        assertNotNull(files);
        assertTrue(files.length > 10);

        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        int customViewCount = 0;
        for (File f : files) {
            Document doc = dbf.newDocumentBuilder().parse(f);
            NodeList all = doc.getElementsByTagName("*");
            for (int i = 0; i < all.getLength(); i++) {
                String tag = ((Element) all.item(i)).getTagName();
                if (!tag.contains(".")) continue;
                // Skip Gradle/data-binding or non-view tags if any, check they are View subclasses
                Class<?> cls;
                try {
                    cls = Class.forName(tag, false, getClass().getClassLoader());
                } catch (ClassNotFoundException e) {
                    throw new AssertionError("Layout " + f.getName() + " references non-existent View class: " + tag, e);
                }
                assertTrue("Class in layout " + f.getName() + " is not a View: " + tag,
                        View.class.isAssignableFrom(cls));
                Constructor<?> ctor = cls.getConstructor(android.content.Context.class, android.util.AttributeSet.class);
                assertNotNull("Missing (Context, AttributeSet) constructor on " + tag, ctor);
                customViewCount++;
            }
            // Also verify map view tags use correct maps package
            String xmlText = new String(Files.readAllBytes(f.toPath()), "UTF-8");
            assertTrue("Layout " + f.getName() + " uses wrong MapView package",
                    !xmlText.contains("org.maplibre.android.MapView"));
        }
        System.out.println("Verified custom View tags count: " + customViewCount);
        assertTrue(customViewCount >= 3);
    }

    @Test
    public void mapViewIsInCorrectMapsPackage() throws Exception {
        Class<?> mapViewClass = Class.forName("org.maplibre.android.maps.MapView");
        assertTrue(View.class.isAssignableFrom(mapViewClass));
    }
}
