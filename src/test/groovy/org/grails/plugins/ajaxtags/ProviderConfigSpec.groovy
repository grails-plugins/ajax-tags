package org.grails.plugins.ajaxtags

import grails.testing.web.taglib.TagLibUnitTest
import spock.lang.Specification

class ProviderConfigSpec extends Specification implements TagLibUnitTest<AjaxTagLib> {

    Closure doWithConfig() {{ config ->
        config.grails.plugin.ajaxtags.provider = 'jquery'
    }}

    void 'the provider name is read from configuration'() {
        expect:
        tagLib.providerName == 'jquery'
        tagLib.provider instanceof JQueryJavascriptProvider
    }
}
