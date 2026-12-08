package com.jwebmp.plugins.quickforms;

import com.jwebmp.core.Page;
import com.jwebmp.plugins.quickforms.annotations.NumberField;
import com.jwebmp.plugins.quickforms.annotations.TextField;
import com.jwebmp.testing.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Serves a page that contains a generated QuickForms form over HTTP using the shared testlib fixture and asserts on
 * the fetched response body.
 */
class QuickFormsPageIntegrationTest extends BaseIntegrationTest {

    @Override
    protected String htmlSupplier() {
        Page<?> page = new Page<>();
        page.getOptions().setDynamicRender(false);
        page.getBody().add(new QuickForms<>(new CustomerForm()));
        return page.toString(true);
    }

    @Test
    @DisplayName("Served page contains the generated Bootstrap 5 / Angular form")
    void servedPageCarriesTheForm() throws Exception {
        runHttpServerSmoke("customerNg_fullName");
    }

    @Override
    protected void validateComponentConsistency(String html) {
        super.validateComponentConsistency(html);
        assertTrue(html.contains("<form #customerNg=\"ngForm\""), html);
        assertTrue(html.contains("[(ngModel)]=\"customerForm.fullName\""), html);
        assertTrue(html.contains("class=\"form-select\""), html);
        assertTrue(html.contains("<button [disabled]=\"customerNg.invalid\" class=\"btn btn-primary\" type=\"submit\">"),
                html);
        assertTrue(html.indexOf("<form") > html.indexOf("<body") && html.indexOf("</form>") < html.indexOf("</body>"),
                "the form must be rendered inside the body");
        assertFalse(html.contains("internalOnly"), html);
    }

    static class Invalid {
        @TextField(minLength = 5, maxLength = 1)
        String name;
        @NumberField
        int ok;
    }

    @Test
    @DisplayName("An invalid object fails when built and never renders a partial form into a page")
    void invalidObjectsFailFastAndNeverRenderPartially() {
        QuickForms<?> forms = new QuickForms<>(new Invalid());
        assertThrows(IllegalArgumentException.class, forms::build);

        // the core swallows exceptions of child components during page rendering, so call build() first to fail fast;
        // in any case no half built form may reach the page
        Page<?> page = new Page<>();
        page.getOptions().setDynamicRender(false);
        page.getBody().add(new QuickForms<>(new Invalid()));
        String html = page.toString(true);
        assertFalse(html.contains("<form"), html);
        assertFalse(html.contains("ngModel"), html);
    }
}
