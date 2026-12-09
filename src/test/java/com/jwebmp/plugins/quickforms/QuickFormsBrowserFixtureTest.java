package com.jwebmp.plugins.quickforms;

import com.jwebmp.testing.BrowserFixture;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Writes the generated form and its model declaration for the browser specs, which compile the template with Angular
 * in Chrome (src/test/browser). The model is written as the TypeScript object literal the generated component carries.
 */
class QuickFormsBrowserFixtureTest {
    @Test
    void writesTheCustomerFormAndItsModel() {
        var forms = new QuickForms<>(new CustomerForm());
        var template = forms.toString(true);
        assertTrue(template.contains("[(ngModel)]=\"customerForm.fullName\""), template);
        BrowserFixture.write("customer-form", template, Map.of());
        BrowserFixture.write("customer-form-model", forms.renderModelDeclaration(), Map.of());

        var readOnly = new QuickForms<>(new CustomerForm()).setReadOnlyOverride(true);
        BrowserFixture.write("customer-form-readonly", readOnly.toString(true), Map.of());
        BrowserFixture.write("customer-form-readonly-model", readOnly.renderModelDeclaration(), Map.of());
    }
}
