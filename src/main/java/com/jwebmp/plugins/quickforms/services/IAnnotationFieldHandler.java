package com.jwebmp.plugins.quickforms.services;

import com.guicedee.client.services.IDefaultService;
import com.jwebmp.core.base.interfaces.IComponentHierarchyBase;
import com.jwebmp.plugins.quickforms.QuickForms;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;

/**
 * Extension point that renders a field carrying a custom (or overridden) annotation. Handlers are discovered through
 * {@link java.util.ServiceLoader} (declare them with {@code provides} in {@code module-info.java}) or registered on a
 * single form with {@link QuickForms#addFieldHandler(IAnnotationFieldHandler)}. A handler takes precedence over the
 * built-in rendering of the same annotation type.
 *
 * @param <A> the annotation this handler renders
 */
public interface IAnnotationFieldHandler<A extends Annotation> extends IDefaultService<IAnnotationFieldHandler<A>> {
    /**
     * @return the annotation type this handler renders
     */
    Class<A> annotationType();

    /**
     * Builds the component for the field. It is added to the form (or the current row) as returned.
     *
     * @param form       the form being generated
     * @param field      the annotated field
     * @param annotation the annotation instance found on the field
     * @return the component to add to the form, never {@code null}
     */
    IComponentHierarchyBase<?, ?> buildField(QuickForms<?> form, Field field, A annotation);
}
