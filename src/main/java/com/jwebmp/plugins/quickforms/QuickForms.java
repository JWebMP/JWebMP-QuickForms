package com.jwebmp.plugins.quickforms;

import com.jwebmp.core.base.html.DivSimple;
import com.jwebmp.core.base.html.interfaces.GlobalChildren;
import com.jwebmp.core.base.html.interfaces.children.FormChildren;
import com.jwebmp.core.base.interfaces.IComponentHierarchyBase;
import com.jwebmp.plugins.bootstrap.forms.BSForm;
import com.jwebmp.plugins.quickforms.annotations.WebFormEndRow;
import com.jwebmp.plugins.quickforms.annotations.WebFormStartRow;
import com.jwebmp.plugins.quickforms.annotations.formtypes.WebForm;
import com.jwebmp.plugins.quickforms.annotations.formtypes.WebFormGroup;
import com.jwebmp.plugins.quickforms.annotations.states.WebField;
import com.jwebmp.plugins.quickforms.annotations.states.WebIgnore;
import com.jwebmp.plugins.quickforms.annotations.wizard.WizardForm;
import com.jwebmp.plugins.quickforms.services.IAnnotationFieldHandler;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.regex.Pattern;

/**
 * Generates a Bootstrap 5 / Angular template-driven form from an annotated object.
 * <p>
 * The form is a JWebMP Bootstrap {@link BSForm} (an AngularForms {@code AngularForm}); every annotated field becomes a
 * {@code BSFormGroup} holding a bound control. Controls are bound with {@code [(ngModel)]="model.field"} where the
 * model name defaults to the decapitalised simple class name of the object and can be changed with
 * {@link #setModelName(String)}. The host Angular component declares that model; {@link #renderModelDeclaration()}
 * produces a TypeScript field initialised from the current values of the object.
 * <p>
 * Fields are processed superclass first, in declaration order. Static, transient and synthetic fields and fields marked
 * with {@code @WebIgnore} are skipped. Fields without any QuickForms annotation are skipped unless
 * {@link #setRenderDefaults(boolean)} is enabled, in which case a control is chosen from the Java type. Unsupported
 * field types, unsupported annotations and invalid constraints fail the build with an exception that names the field
 * instead of being logged and skipped.
 * <p>
 * Every fluent setter returns the generic self type {@code J}. Configuration must be complete before the form is
 * built, which happens on the first call to {@link #build()}, {@link #getForm()} or rendering.
 *
 * @param <J> the self type
 */
public class QuickForms<J extends QuickForms<J>> extends DivSimple<J> {
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");
    private static final Pattern FORM_ID = Pattern.compile("[A-Za-z][A-Za-z0-9_-]*");

    private Object object;
    private String modelName;
    private boolean readOnlyOverride;
    private boolean renderDefaults;
    private final List<IAnnotationFieldHandler<?>> handlers = new ArrayList<>();

    private BSForm<?> form;
    private final Map<String, Object> modelDefaults = new LinkedHashMap<>();

    /**
     * Creates a form for the given annotated object.
     *
     * @param object the object whose annotated fields become form controls
     */
    public QuickForms(Object object) {
        setObject(object);
    }

    /**
     * For subclasses that supply the object later with {@link #setObject(Object)}.
     */
    protected QuickForms() {}

    private void assertNotBuilt() {
        if (form != null) {
            throw new IllegalStateException("The form has already been built; configure QuickForms before rendering");
        }
    }

    /**
     * @return the object the form is generated from
     */
    public Object getObject() {
        return object;
    }

    /**
     * Sets the object the form is generated from.
     *
     * @param object the object, never {@code null}
     * @return this
     * @throws IllegalArgumentException if the object is {@code null}
     * @throws IllegalStateException    if the form has already been built
     */
    @SuppressWarnings("unchecked")
    public J setObject(Object object) {
        assertNotBuilt();
        if (object == null) {
            throw new IllegalArgumentException("QuickForms requires an object to build a form from");
        }
        this.object = object;
        return (J) this;
    }

    /**
     * @return the Angular model name controls are bound under; the decapitalised simple class name unless set
     */
    public String getModelName() {
        if (modelName != null) {
            return modelName;
        }
        if (object == null) {
            throw new IllegalStateException("The model name is derived from the object, which has not been set");
        }
        String simple = object.getClass().getSimpleName();
        if (simple.isEmpty() || !IDENTIFIER.matcher(simple).matches()) {
            return "model";
        }
        return Character.toLowerCase(simple.charAt(0)) + simple.substring(1);
    }

    /**
     * Sets the Angular model name controls are bound under, e.g. {@code customer} gives
     * {@code [(ngModel)]="customer.name"}.
     *
     * @param modelName a TypeScript identifier
     * @return this
     * @throws IllegalArgumentException if the name is not an identifier
     * @throws IllegalStateException    if the form has already been built
     */
    @SuppressWarnings("unchecked")
    public J setModelName(String modelName) {
        assertNotBuilt();
        if (modelName == null || !IDENTIFIER.matcher(modelName).matches()) {
            throw new IllegalArgumentException("The model name must be an identifier, was: " + modelName);
        }
        this.modelName = modelName;
        return (J) this;
    }

    /**
     * @return true when every control is rendered read only unless the field is marked {@code @WebEditable}
     */
    public boolean isReadOnlyOverride() {
        return readOnlyOverride;
    }

    /**
     * Renders every control read only (checkboxes, switches and selects are disabled) except fields marked
     * {@code @WebEditable}.
     *
     * @param readOnlyOverride true to make the form read only
     * @return this
     */
    @SuppressWarnings("unchecked")
    public J setReadOnlyOverride(boolean readOnlyOverride) {
        assertNotBuilt();
        this.readOnlyOverride = readOnlyOverride;
        return (J) this;
    }

    /**
     * @return true when fields without a QuickForms annotation are rendered from their Java type
     */
    public boolean isRenderDefaults() {
        return renderDefaults;
    }

    /**
     * Renders fields without a QuickForms annotation with a control chosen from their Java type (text, number,
     * checkbox, select, date, date time or time). Fields of any other type fail the build; mark them
     * {@code @WebIgnore}.
     *
     * @param renderDefaults true to render un-annotated fields
     * @return this
     */
    @SuppressWarnings("unchecked")
    public J setRenderDefaults(boolean renderDefaults) {
        assertNotBuilt();
        this.renderDefaults = renderDefaults;
        return (J) this;
    }

    /**
     * Registers a handler for one annotation type on this form only. Handlers registered here are consulted before
     * the {@link ServiceLoader} discovered ones and before the built-in rendering.
     *
     * @param handler the handler
     * @return this
     */
    @SuppressWarnings("unchecked")
    public J addFieldHandler(IAnnotationFieldHandler<?> handler) {
        assertNotBuilt();
        if (handler == null || handler.annotationType() == null) {
            throw new IllegalArgumentException("A field handler and its annotation type are required");
        }
        handlers.add(handler);
        return (J) this;
    }

    /**
     * @return the Bootstrap form, built on first access
     */
    public BSForm<?> getForm() {
        return build();
    }

    /**
     * The values of the object's rendered fields by field name, as JSON-compatible values (strings, numbers,
     * booleans, lists of strings).
     *
     * @return an unmodifiable view, built on first access
     */
    public Map<String, Object> getModelDefaults() {
        build();
        return Collections.unmodifiableMap(modelDefaults);
    }

    /**
     * Renders the TypeScript field declaration for the Angular component hosting the form, initialised from the
     * current values of the object, e.g. {@code customer = {"name":"Ann","age":3};}.
     *
     * @return the declaration
     */
    public String renderModelDeclaration() {
        build();
        return getModelName() + " = " + JsonLiterals.render(modelDefaults) + ";";
    }

    /**
     * Builds the form from the object. Safe to call repeatedly; the form is built once.
     *
     * @return the built form
     * @throws IllegalStateException         if there is no object, a row is unbalanced, annotations conflict, or the
     *                                       object has nothing to render
     * @throws IllegalArgumentException      for an invalid constraint (negative or inverted length/range, invalid
     *                                       regular expression, invalid form name)
     * @throws UnsupportedOperationException for an unsupported field type or annotation
     */
    public BSForm<?> build() {
        if (form != null) {
            return form;
        }
        if (object == null) {
            throw new IllegalStateException("QuickForms has no object to build a form from");
        }
        Class<?> type = object.getClass();
        rejectUnsupportedTypeAnnotations(type);

        WebForm webForm = type.getAnnotation(WebForm.class);
        String formId = webForm != null ? webForm.name() : defaultFormId(type);
        if (!FORM_ID.matcher(formId).matches()) {
            throw new IllegalArgumentException("@WebForm name on " + type.getName()
                    + " must start with a letter and contain only letters, digits, '_' or '-', was: '" + formId + "'");
        }
        if (formId.equals(getModelName())) {
            throw new IllegalStateException("The form id '" + formId + "' equals the model name; both are Angular"
                    + " template names and the form reference would shadow the model. Use setModelName(...) or a"
                    + " different @WebForm name.");
        }
        BSForm<?> built = new BSForm<>(formId, null);
        if (webForm != null) {
            if (!webForm.classes().isBlank()) {
                built.addClass(webForm.classes());
            }
            if (!webForm.style().isBlank()) {
                built.asAttributeBase().addStyle(webForm.style());
            }
            if (webForm.inline()) {
                built.addClass("row row-cols-lg-auto g-3 align-items-center");
            }
        }

        FieldRenderer renderer = new FieldRenderer(this, built, formId, webForm != null && webForm.inline());
        Map<String, Object> defaults = new LinkedHashMap<>();
        List<FormChildren> buttons = new ArrayList<>();
        DivSimple<?> row = null;
        int rendered = 0;

        for (Field field : allFields(type)) {
            if (isSkipped(field)) {
                continue;
            }
            boolean endsRow = field.isAnnotationPresent(WebFormEndRow.class);
            WebFormStartRow startsRow = field.getAnnotation(WebFormStartRow.class);
            if (endsRow && row == null && startsRow == null) {
                throw new IllegalStateException("@WebFormEndRow on " + describe(field) + " has no open row; mark the"
                        + " first field of the row with @WebFormStartRow");
            }

            Rendered result = renderer.render(field, findHandler(field), allowDefaults());
            if (result == null) {
                if (endsRow || startsRow != null) {
                    throw new IllegalStateException("@WebFormStartRow/@WebFormEndRow on " + describe(field)
                            + " requires the field to be rendered");
                }
                continue;
            }
            rendered++;
            if (result.button()) {
                buttons.add((FormChildren) result.component());
                continue;
            }
            if (startsRow != null) {
                row = renderer.newRow(startsRow);
                built.add((FormChildren) row);
            }
            applyWebField(field, result.component());
            if (row != null) {
                renderer.markAsColumn(result.component());
                row.add((GlobalChildren) result.component());
            } else {
                built.add((FormChildren) result.component());
            }
            if (endsRow) {
                row = null;
            }
            if (result.modelName() != null) {
                defaults.putAll(renderer.modelDefault(object, field, result));
            }
        }
        if (rendered == 0) {
            throw new IllegalStateException(type.getName() + " has no renderable fields; annotate fields with the"
                    + " QuickForms annotations or enable setRenderDefaults(true)");
        }
        for (FormChildren button : buttons) {
            built.add(button);
        }
        modelDefaults.putAll(defaults);
        this.form = built;
        return built;
    }

    private boolean allowDefaults() {
        return renderDefaults;
    }

    private static void applyWebField(Field field, IComponentHierarchyBase<?, ?> component) {
        WebField webField = field.getAnnotation(WebField.class);
        if (webField == null) {
            return;
        }
        if (!webField.classes().isBlank()) {
            component.addClass(webField.classes());
        }
        if (!webField.style().isBlank()) {
            component.asAttributeBase().addStyle(webField.style());
        }
    }

    @Override
    protected void init() {
        if (!isInitialized()) {
            add(build());
        }
        super.init();
    }

    private IAnnotationFieldHandler<?> findHandler(Field field) {
        for (IAnnotationFieldHandler<?> handler : handlers) {
            if (field.isAnnotationPresent(handler.annotationType())) {
                return handler;
            }
        }
        List<IAnnotationFieldHandler<?>> discovered = new ArrayList<>();
        ServiceLoader.load(IAnnotationFieldHandler.class).forEach(discovered::add);
        discovered.sort((a, b) -> a.sortOrder().compareTo(b.sortOrder()));
        for (IAnnotationFieldHandler<?> handler : discovered) {
            if (field.isAnnotationPresent(handler.annotationType())) {
                return handler;
            }
        }
        return null;
    }

    private static void rejectUnsupportedTypeAnnotations(Class<?> type) {
        for (Class<? extends Annotation> unsupported : List.of(WizardForm.class, WebFormGroup.class)) {
            if (type.isAnnotationPresent(unsupported)) {
                throw new UnsupportedOperationException("@" + unsupported.getSimpleName() + " on " + type.getName()
                        + " is not supported by Bootstrap 5 QuickForms");
            }
        }
    }

    private static String defaultFormId(Class<?> type) {
        String simple = type.getSimpleName();
        String base = simple.isEmpty() || !IDENTIFIER.matcher(simple).matches() ? "quick" : simple;
        return Character.toLowerCase(base.charAt(0)) + base.substring(1) + "Form";
    }

    /**
     * Fields of the class and its superclasses, superclass fields first.
     */
    static List<Field> allFields(Class<?> type) {
        List<Class<?>> chain = new ArrayList<>();
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            chain.add(0, current);
        }
        List<Field> fields = new ArrayList<>();
        for (Class<?> current : chain) {
            Collections.addAll(fields, current.getDeclaredFields());
        }
        return fields;
    }

    private static boolean isSkipped(Field field) {
        int modifiers = field.getModifiers();
        return Modifier.isStatic(modifiers) || Modifier.isTransient(modifiers) || field.isSynthetic()
                || field.isAnnotationPresent(WebIgnore.class);
    }

    static String describe(Field field) {
        return field.getDeclaringClass().getSimpleName() + "." + field.getName();
    }

    /**
     * Outcome of rendering one field.
     *
     * @param component the component to add
     * @param modelName the model property the control is bound to, or null for non-input components
     * @param button    true when the component is a button, which is added after all fields
     * @param options   enum option names when the control is a select, else null
     */
    record Rendered(IComponentHierarchyBase<?, ?> component, String modelName, boolean button, List<String> options) {}

}
