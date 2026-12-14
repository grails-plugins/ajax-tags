package org.grails.plugins.ajaxtags

import grails.testing.web.taglib.TagLibUnitTest
import spock.lang.Specification

/**
 * The JavaScript the fetch provider generates. It was also checked in a browser
 * against a server that echoes each request; these tests keep it from drifting.
 */
class FetchJavascriptProviderSpec extends Specification implements TagLibUnitTest<AjaxTagLib> {

    def setup() {
        tagLib.provider = new FetchJavascriptProvider()
    }

    private String remoteFunction(String attrs) {
        applyTemplate("<g:remoteFunction ${attrs}/>")
    }

    void 'a remote call without options'() {
        expect:
        remoteFunction('controller="book" action="show" id="1"') ==
                "(async()=>{let XMLHttpRequest={status:0,statusText:'',responseText:'',getResponseHeader:()=>null}," +
                "textStatus='error',errorThrown='',data,_r,_t;" +
                "try{_r=await fetch('/book/show/1',{method:'POST',headers:{'X-Requested-With':'XMLHttpRequest'}});" +
                "_t=await _r.text();" +
                "XMLHttpRequest={status:_r.status,statusText:_r.statusText,responseText:_t,getResponseHeader:n=>_r.headers.get(n)};" +
                "if(_r.ok||_r.status==304){textStatus='parsererror';" +
                "data=((c=_r.headers.get('Content-Type'))=>/\\bjson\\b/.test(c)?JSON.parse(_t)" +
                ":/\\bxml\\b/.test(c)?new DOMParser().parseFromString(_t,'application/xml'):_t)();" +
                "textStatus='success'}else errorThrown=_r.statusText}catch(_e){errorThrown=_e}})();"
    }

    void 'callbacks run in the same order as with jQuery'() {
        when:
        def result = remoteFunction('action="show" update="[success: \'ok\', failure: \'err\']" onLoading="a()" onLoaded="b()" ' +
                'onSuccess="c()" onFailure="d()" onComplete="e()"')

        then:
        result.startsWith('a();(async()=>{const _u=(i,h)=>')
        result.endsWith("if(textStatus=='success'){b();typeof data=='string'&&_u('ok',data);c();}" +
                "else{_u('err',XMLHttpRequest.responseText);d();}e();})();")
    }

    void 'the update helper is only emitted when there is an update element'() {
        expect:
        !remoteFunction('action="show" onSuccess="c()"').contains('_u')
        remoteFunction('action="show" update="out"').contains("const _u=(i,h)=>{const n=document.getElementById(i);")
    }

    void 'Map params are sent as an encoded body'() {
        expect:
        remoteFunction('action="save" params="[q: \'it\\\'s\', n: 1]"').contains(
                "headers:{'X-Requested-With':'XMLHttpRequest','Content-Type':'application/x-www-form-urlencoded; charset=UTF-8'}," +
                "body:String(new URLSearchParams({'q':'it\\u0027s','n':'1'}))")
    }

    void 'GET sends the params in the query string'() {
        when:
        def result = remoteFunction('action="search" method="get" params="[q: \'x\']"')

        then:
        result.contains("fetch('/test/search'+'?'+String(new URLSearchParams({'q':'x'})),{method:'GET',")
        !result.contains('body:')
        !result.contains('Content-Type\':\'application/x-www')
    }

    void 'String params are a JavaScript expression'() {
        expect:
        remoteFunction('action="save" params="\'a=\'+encodeURIComponent(v)"').contains("body:String('a='+encodeURIComponent(v))")
    }

    void 'dataType sets the Accept header and how the response is parsed'() {
        when:
        def result = remoteFunction('action="ping" dataType="json"')

        then:
        result.contains("'Accept':'application/json, text/javascript, */*; q=0.01'")
        result.contains("textStatus='parsererror';data=JSON.parse(_t);textStatus='success'")
    }

    void 'asynchronous and unsupported callbacks are dropped from the element'() {
        when:
        def result = applyTemplate('<g:remoteLink action="show" asynchronous="false" on404="nope()">x</g:remoteLink>')

        then:
        !result.contains('asynchronous')
        !result.contains('nope')
    }

    void 'formRemote and submitToRemote serialize the form with FormData'() {
        expect:
        applyTemplate('<g:formRemote name="f" url="[action: \'save\']"></g:formRemote>')
                .contains('body:String(new URLSearchParams(new FormData(this)))')
        applyTemplate('<g:submitToRemote url="[action: \'save\']" value="Go"/>')
                .contains("body:String(new URLSearchParams(new FormData(this.closest('form'))))")
    }

    void 'remoteField sends the encoded field value'() {
        expect:
        applyTemplate('<g:remoteField action="search" name="q"/>')
                .contains("body:String('value='+encodeURIComponent(this.value))")
        applyTemplate('<g:remoteField action="search" name="q" params="[x: 1]"/>')
                .contains("body:String(new URLSearchParams({'x':'1','value':this.value}))")
    }
}
