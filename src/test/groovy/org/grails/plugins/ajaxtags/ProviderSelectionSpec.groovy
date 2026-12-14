package org.grails.plugins.ajaxtags

import grails.testing.web.taglib.TagLibUnitTest
import spock.lang.Specification

class ProviderSelectionSpec extends Specification implements TagLibUnitTest<AjaxTagLib> {

    def cleanup() {
        tagLib.provider = null
        tagLib.providerName = 'fetch'
    }

    void 'the fetch provider is the default'() {
        expect:
        tagLib.provider instanceof FetchJavascriptProvider
        applyTemplate('<g:remoteFunction action="show"/>').contains("fetch('")
    }

    void 'grails.plugin.ajaxtags.provider selects a built-in provider'() {
        when:
        tagLib.providerName = name

        then:
        providerClass.isInstance(tagLib.provider)

        where:
        name       | providerClass
        'jquery'   | JQueryJavascriptProvider
        ' jQuery ' | JQueryJavascriptProvider
        'fetch'    | FetchJavascriptProvider
    }

    void 'an unknown provider name fails with the names it accepts'() {
        when:
        tagLib.providerName = 'prototype'
        tagLib.provider

        then:
        IllegalStateException e = thrown()
        e.message.contains('[prototype]')
        e.message.contains('[fetch, jquery]')
    }

    void 'a provider set on the taglib, as a declared bean is, wins over the name'() {
        given:
        def custom = new JavascriptProvider() {
            def doRemoteFunction(taglib, attrs, out) { out << 'custom();' }
            def prepareAjaxForm(attrs) {}
        }

        when:
        tagLib.providerName = 'jquery'
        tagLib.provider = custom

        then:
        applyTemplate('<g:remoteFunction action="show"/>') == 'custom();'
    }
}
