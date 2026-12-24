package com.digitalharbor.duckstore.store;

import com.digitalharbor.duckstore.store.packaging.ProtectionSelector;
import com.digitalharbor.duckstore.store.pricing.PricingEngine;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/** The real pricing and packaging components, wired without web server or database. */
final class TestPricing {

    private static final AnnotationConfigApplicationContext CONTEXT = new AnnotationConfigApplicationContext(
            "com.digitalharbor.duckstore.store.pricing", "com.digitalharbor.duckstore.store.packaging");

    private TestPricing() {
    }

    static PricingEngine engine() {
        return CONTEXT.getBean(PricingEngine.class);
    }

    static ProtectionSelector protection() {
        return CONTEXT.getBean(ProtectionSelector.class);
    }
}
