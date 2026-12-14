package org.grails.plugins.ajaxtags

import grails.testing.web.taglib.TagLibUnitTest
import org.grails.taglib.GrailsTagException
import spock.lang.Issue
import spock.lang.Specification

class AjaxTagLibSpec extends Specification implements TagLibUnitTest<AjaxTagLib> {

    def setup() {
        tagLib.provider = new TestProvider()
    }

    void 'test remoteForm with params attribute'() {
        when:
        def template = '<g:formRemote name="myForm" url="[controller:\'person\', action:\'list\']" params="[var1:\'one\', var2:\'two\']"><g:textField name="foo" /></g:formRemote>'
        applyTemplate(template)

        then:
        GrailsTagException e = thrown()
        e.message.endsWith 'Tag [formRemote] does not support the [params] attribute - add a \'params\' key to the [url] attribute instead.'
    }

    void 'test formRemote with String url'() {
        when:
        def template = '''\
<g:formRemote name="myForm" method="GET" url="/dirt-grails/ruleDetails/saveDynamicParameters" >\
<g:textField name="foo" />\
</g:formRemote>'''
        def result = applyTemplate(template)

        then:
        result == '''\
<form onsubmit="<remote>return false" method="GET" \
action="/dirt-grails/ruleDetails/saveDynamicParameters" id="myForm"><input type="text" name="foo" value="" id="foo" /></form>'''
    }

    /**
     * <p>Tests that the 'formRemote' tag defaults to supplied 'method'
     * and 'action' attributes in fallback mode, i.e. when javascript
     * is unavailable or disabled.</p>
     *
     * <p>Also makes sure no regressions on http://jira.codehaus.org/browse/GRAILS-3330</p>
     */
    @Issue('GRAILS-3330')
    void 'test formRemote with overrides'() {
        when:
        def template = '''\
<g:formRemote name="myForm" method="GET" action="/person/showOld?var1=one&var2=two"
              url="[controller:'person', action:'show', params: [var1:'one', var2:'two']]" >\
<g:textField name="foo" />\
</g:formRemote>'''
        def result = applyTemplate(template)

        then:
        result == '''\
<form onsubmit="<remote>return false" method="GET" \
action="/person/showOld?var1=one&amp;var2=two" id="myForm"><input type="text" name="foo" value="" id="foo" /></form>'''
    }

    void 'formRemote HTML-encodes its attributes'() {
        when:
        def result = applyTemplate('<g:formRemote name="f" url="/save" title="${t}"></g:formRemote>', [t: '"><script>x</script>'])

        then:
        result.contains('title="&quot;&gt;&lt;script&gt;x&lt;/script&gt;"')
        !result.contains('<script>')
    }

    void 'submitToRemote HTML-encodes its attributes and renders a void input'() {
        when:
        def result = applyTemplate('<g:submitToRemote url="/save" value="Go" class="${t}"/>', [t: '"><script>x</script>'])

        then:
        result == '<input onclick="<remote>return false" type="button" value="Go" class="&quot;&gt;&lt;script&gt;x&lt;/script&gt;" />'
    }

    void 'remoteLink escapes the generated handler for its attribute'() {
        given:
        tagLib.provider = new JQueryJavascriptProvider()

        when:
        def result = applyTemplate("<g:remoteLink action='show' onSuccess='alert(\"a\" && b)'>x</g:remoteLink>")

        then:
        result.contains('success:function(data,textStatus){alert(&quot;a&quot; &amp;&amp; b);}')
    }

    void 'remoteField URL-encodes the value it sends'() {
        given:
        tagLib.provider = new JQueryJavascriptProvider()

        expect:
        applyTemplate('<g:remoteField action="search" name="q"/>') ==
                '<input type="text" name="q" value="" onkeyup="jQuery.ajax({type:\'POST\',' +
                'data:\'value=\'+encodeURIComponent(this.value), url:\'/test/search\',' +
                'success:function(data,textStatus){},error:function(XMLHttpRequest,textStatus,errorThrown){}});" />'
    }

    void 'remoteField appends the value to String params and encodes paramName'() {
        given:
        tagLib.provider = new JQueryJavascriptProvider()

        expect:
        applyTemplate('<g:remoteField action="search" name="q" paramName="a b" params="\'x=1&\'"/>')
                .contains("data:'x=1&amp;'+'a+b='+encodeURIComponent(this.value),")
    }

    void 'remoteField sends the field value when params is a Map'() {
        given:
        tagLib.provider = new JQueryJavascriptProvider()

        expect:
        applyTemplate('<g:remoteField action="search" name="q" params="[x: 1]"/>')
                .contains("data:{'x': '1','value': this.value},")
    }

    @Issue('GRAILS-4672')
    void 'test remoteLink with space before GString variable'() {
        when:
        def template = '<g:remoteLink controller="people" action="theAction" params="someParams" update="success" onComplete="doSomething();" title="The Album Is ${variable}" class="hoverLT">${variable}</g:remoteLink>'
        def result = applyTemplate(template, [variable: 'Undertow'])

        then:
        result.contains 'title="The Album Is Undertow"'
    }

    @Issue('GRAILS-4672')
    void 'test remoteLink with space before and after GString variable'() {
        when:
        def template = '<g:remoteLink controller="people" action="theAction" params="someParams" update="success" onComplete="doSomething();" title="The Album Is ${variable} By Tool" class="hoverLT">${variable}</g:remoteLink>'
        def result = applyTemplate(template, [variable: 'Undertow'])

        then:
        result.contains 'title="The Album Is Undertow By Tool"'
    }
}


class TestProvider implements JavascriptProvider {
    def doRemoteFunction(Object taglib, Object attrs, Object out) {
        out << "<remote>"
    }

    def prepareAjaxForm(Object attrs) {}
}