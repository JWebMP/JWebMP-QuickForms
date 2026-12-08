import com.guicedee.client.services.config.IGuiceScanModuleExclusions;
import com.jwebmp.plugins.quickforms.implementations.QuickFormsExclusionsModule;
import com.jwebmp.plugins.quickforms.services.IAnnotationFieldHandler;

/**
 * Generates Bootstrap 5 / Angular template-driven forms from annotated objects. The generated form is a JWebMP
 * Bootstrap {@code BSForm} (which extends the AngularForms {@code AngularForm}); the annotations come from the
 * framework neutral QuickForms Annotations module.
 */
module com.jwebmp.plugins.quickforms {
    exports com.jwebmp.plugins.quickforms;
    exports com.jwebmp.plugins.quickforms.services;

    requires transitive com.jwebmp.plugins.quickforms.annotations;
    requires transitive com.jwebmp.plugins.bootstrap;
    requires transitive com.jwebmp.core;
    requires com.jwebmp.angular.forms;
    requires com.guicedee.client;
    requires com.jwebmp.client;

    uses IAnnotationFieldHandler;

    provides IGuiceScanModuleExclusions with
            QuickFormsExclusionsModule;

    opens com.jwebmp.plugins.quickforms to
            com.google.guice,
            com.jwebmp.core,
            tools.jackson.databind;
    opens com.jwebmp.plugins.quickforms.services to
            com.google.guice,
            com.jwebmp.core,
            tools.jackson.databind;
    opens com.jwebmp.plugins.quickforms.implementations to
            com.google.guice;
}
