package org.grails.plugins.ajaxtags

import grails.testing.web.taglib.TagLibUnitTest
import spock.lang.Specification

/**
 * The JavaScript the jQuery provider generates. Pages written for it depend on this
 * output, so it should only change on purpose.
 */
class JQueryJavascriptProviderSpec extends Specification implements TagLibUnitTest<AjaxTagLib> {

    def setup() {
        tagLib.provider = new JQueryJavascriptProvider()
    }

    void 'remoteFunction posts to the link and writes the response to the update element'() {
        expect:
        applyTemplate('<g:remoteFunction controller="book" action="show" id="1" update="details"/>') ==
                "jQuery.ajax({type:'POST', url:'/book/show/1'," +
                "success:function(data,textStatus){jQuery('#details').html(data);}," +
                "error:function(XMLHttpRequest,textStatus,errorThrown){}});"
    }

    void 'callbacks run in order around the update'() {
        expect:
        applyTemplate('<g:remoteFunction action="show" update="details" onLoading="a()" onLoaded="b()" ' +
                'onSuccess="c()" onFailure="d()" onComplete="e()"/>') ==
                "a();jQuery.ajax({type:'POST', url:'/test/show'," +
                "success:function(data,textStatus){b();jQuery('#details').html(data);c();}," +
                "error:function(XMLHttpRequest,textStatus,errorThrown){d();}," +
                "complete:function(XMLHttpRequest,textStatus){e()}});"
    }

    void 'an update Map writes the failure response to its own element'() {
        expect:
        applyTemplate('<g:remoteFunction action="show" update="[success: \'ok\', failure: \'err\']"/>') ==
                "jQuery.ajax({type:'POST', url:'/test/show'," +
                "success:function(data,textStatus){jQuery('#ok').html(data);}," +
                "error:function(XMLHttpRequest,textStatus,errorThrown){jQuery('#err').html(XMLHttpRequest.responseText);}});"
    }

    void 'Map params become a JavaScript-escaped data object'() {
        expect:
        applyTemplate('<g:remoteFunction action="search" method="GET" params="[q: \'it\\\'s\', n: 1]"/>') ==
                "jQuery.ajax({type:'GET',data:{'q': 'it\\u0027s','n': '1'}, url:'/test/search'," +
                "success:function(data,textStatus){},error:function(XMLHttpRequest,textStatus,errorThrown){}});"
    }

    void 'dataType, a synchronous call, before and after are passed through'() {
        expect:
        applyTemplate('<g:remoteFunction action="ping" dataType="json" asynchronous="false" before="b()" after="a()"/>') ==
                "b();jQuery.ajax({type:'POST',async:false,dataType:'json', url:'/test/ping'," +
                "success:function(data,textStatus){},error:function(XMLHttpRequest,textStatus,errorThrown){}});a();"
    }

    void 'unsupported onX callbacks are dropped, not rendered as attributes'() {
        when:
        def result = applyTemplate('<g:remoteLink action="show" on404="nope()" onUninitialized="nope()">x</g:remoteLink>')

        then:
        !result.contains('nope')
    }

    void 'formRemote serializes the form'() {
        expect:
        applyTemplate('<g:formRemote name="f" url="[action: \'save\']"></g:formRemote>')
                .contains("onsubmit=\"jQuery.ajax({type:'POST',data:jQuery(this).serialize(), url:'/test/save',")
    }

    void 'submitToRemote serializes the enclosing form'() {
        expect:
        applyTemplate('<g:submitToRemote url="[action: \'save\']" value="Go"/>')
                .contains("onclick=\"jQuery.ajax({type:'POST',data:jQuery(this).parents('form:first').serialize(), url:'/test/save',")
    }
}
