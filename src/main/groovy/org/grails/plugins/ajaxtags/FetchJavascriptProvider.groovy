/*
 * Copyright 2015 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.grails.plugins.ajaxtags

/**
 * Generates plain JavaScript that makes the remote call with {@code fetch()}. The
 * page needs no library.
 *
 * <p>The code is self-contained and keeps the parts of jQuery's behaviour that
 * existing pages depend on:</p>
 * <ul>
 *   <li>the {@code X-Requested-With: XMLHttpRequest} header, which Grails uses for
 *   {@code request.xhr}, and an {@code Accept} header matching {@code dataType}</li>
 *   <li>a response with an HTTP error status runs the failure callbacks</li>
 *   <li>{@code <script>} elements in a response written to an {@code update}
 *   element are run. A response parsed as JSON or XML is not written there.</li>
 *   <li>callback snippets can use {@code data}, {@code textStatus},
 *   {@code XMLHttpRequest} and {@code errorThrown}, as they could with jQuery</li>
 * </ul>
 *
 * <p>A request other than GET or HEAD to the page's own origin carries the request's
 * CSRF token, when Spring Security has put one in the request, in the header the
 * token names. jQuery pages attached it in a global {@code ajaxSend} hook, which
 * {@code fetch()} does not run.</p>
 *
 * <p>{@code asynchronous="false"} is ignored: {@code fetch()} has no synchronous
 * mode.</p>
 */
class FetchJavascriptProvider implements JavascriptProvider {

    /**
     * The request attributes Spring Security's CsrfFilter puts the token in: the
     * CsrfToken class name, and the token's parameter name, {@code _csrf} by default.
     * Read by name, so the plugin needs no Spring Security on its classpath.
     */
    private static final List<String> CSRF_TOKEN_ATTRIBUTES = ['org.springframework.security.web.csrf.CsrfToken', '_csrf']

    private static final Map<String, String> ACCEPT = [
            json  : 'application/json, text/javascript, */*; q=0.01',
            xml   : 'application/xml, text/xml, */*; q=0.01',
            html  : 'text/html, */*; q=0.01',
            text  : 'text/plain, */*; q=0.01',
            script: 'text/javascript, application/javascript, application/ecmascript, application/x-ecmascript, */*; q=0.01'
    ]

    /**
     * Writes an element's content from an HTML string and runs the scripts in it,
     * in document order, as jQuery's html() does. Scripts added with innerHTML do
     * not run, so each is replaced by a copy made with createElement.
     */
    private static final String UPDATE_FUNCTION = "const _u=(i,h)=>{const n=document.getElementById(i);if(n){n.innerHTML=h;" +
            "for(const o of n.querySelectorAll('script')){const s=document.createElement('script');" +
            "for(const a of o.attributes)s.setAttribute(a.name,a.value);s.async=false;s.text=o.text;o.replaceWith(s)}}};"

    def doRemoteFunction(taglib, attrs, out) {
        if (attrs.onLoading) {
            out << "${attrs.onLoading};"
        }

        String method = (attrs.remove('method') ?: 'POST').toString().toUpperCase()
        attrs.remove('asynchronous')
        String dataType = attrs.remove('dataType')?.toString()
        String data = buildData(attrs)
        String url = attrs.url ? taglib.createLink(attrs.remove('url')) : taglib.createLink(attrs)

        boolean dataInUrl = data && method in ['GET', 'HEAD']
        String urlExpression = js(url)
        if (dataInUrl) {
            urlExpression += "+'${url.contains('?') ? '&' : '?'}'+String(${data})"
        }

        String headers = "'X-Requested-With':'XMLHttpRequest'" + csrfHeader(taglib, method, url)
        if (dataType && ACCEPT[dataType]) {
            headers += ",'Accept':'${ACCEPT[dataType]}'"
        }
        String body = ''
        if (data && !dataInUrl) {
            headers += ",'Content-Type':'application/x-www-form-urlencoded; charset=UTF-8'"
            body = ",body:String(${data})"
        }

        def update = attrs.update
        String successId = update instanceof Map ? update.success : update
        String failureId = update instanceof Map ? update.failure : null

        out << '(async()=>{'
        if (successId || failureId) {
            out << UPDATE_FUNCTION
        }
        out << "let XMLHttpRequest={status:0,statusText:'',responseText:'',getResponseHeader:()=>null}," +
                "textStatus='error',errorThrown='',data,_r,_t;"
        out << "try{_r=await fetch(${urlExpression},{method:${js(method)},headers:{${headers}}${body}});_t=await _r.text();"
        out << "XMLHttpRequest={status:_r.status,statusText:_r.statusText,responseText:_t," +
                "getResponseHeader:n=>_r.headers.get(n)};"
        out << "if(_r.ok||_r.status==304){textStatus='parsererror';data=${parse(dataType)};textStatus='success'}" +
                "else errorThrown=_r.statusText"
        out << '}catch(_e){errorThrown=_e}'

        // Only a response that was not parsed is written into the page: one parsed
        // as JSON or XML is data, not markup. Compare with the text rather than test
        // for a string, as a JSON string parses to one; it never equals its own text.
        String onSuccess = (attrs.onLoaded ? "${attrs.onLoaded};" : '') +
                (successId ? "data===_t&&_u(${js(successId)},_t);" : '') +
                (attrs.onSuccess ? "${attrs.onSuccess};" : '')
        String onFailure = (failureId ? "_u(${js(failureId)},XMLHttpRequest.responseText);" : '') +
                (attrs.onFailure ? "${attrs.onFailure};" : '')
        if (onSuccess || onFailure) {
            out << "if(textStatus=='success'){${onSuccess}}"
            if (onFailure) {
                out << "else{${onFailure}}"
            }
        }
        if (attrs.onComplete) {
            out << "${attrs.onComplete};"
        }
        out << '})();'

        // Remove every onX callback, including ones this provider doesn't support,
        // so the tags don't render them as HTML attributes.
        attrs.keySet().findAll { it ==~ /on(\p{Upper}|\d)\w+/ }.each { attrs.remove(it) }

        out
    }

    def prepareAjaxForm(attrs) {
        if (attrs.forSubmitTag) {
            attrs.params = "new URLSearchParams(new FormData(this.closest('form')))"
        } else {
            attrs.params = "new URLSearchParams(new FormData(this))"
        }
    }

    /**
     * The CSRF token header, preceded by a comma, or an empty String when the
     * request does not need it, goes to another origin, or the request has no token.
     */
    private static String csrfHeader(taglib, String method, String url) {
        if (method in ['GET', 'HEAD'] || !isSameOrigin(url)) {
            return ''
        }
        def request = taglib.request
        def token = CSRF_TOKEN_ATTRIBUTES.findResult { request.getAttribute(it) }
        String name = token?.headerName
        String value = token?.token
        name && value ? ",${js(name)}:${js(value)}" : ''
    }

    /**
     * Whether a URL resolves against the page's own origin: it names no scheme and
     * is not protocol-relative. It is read as browsers read it, which drop tabs and
     * newlines, trim spaces and control characters, and take a backslash for a slash.
     */
    static boolean isSameOrigin(String url) {
        String u = url.replaceAll(/[\t\n\r]/, '').replaceAll(/^[\x00-\x20]+/, '')
        !(u ==~ /(?s)[A-Za-z][A-Za-z0-9+.\-]*:.*/) && !(u ==~ /(?s)[\/\\]{2}.*/)
    }

    /**
     * The request parameters as a JavaScript expression whose String value is the
     * encoded query, or null if there are none. A String params attribute is
     * already such an expression. Maps become a URLSearchParams.
     */
    private String buildData(attrs) {
        def params = attrs.remove('params')
        def jsParams = attrs.remove('jsParams')
        if (params != null && !(params instanceof Map)) {
            return params.toString()
        }
        Map all = [:]
        if (params instanceof Map) {
            all.putAll(params)
        }
        if (jsParams instanceof Map) {
            all.putAll(jsParams)
        }
        if (!all) {
            return null
        }
        'new URLSearchParams({' + all.collect { k, v ->
            js(k.toString()) + ':' + (v instanceof JavascriptValue ? v.value : js(v.toString()))
        }.join(',') + '})'
    }

    /**
     * The expression that turns the response text into the callbacks' data: parsed
     * by dataType, or when it is absent by the response's Content-Type, as jQuery
     * does.
     */
    private static String parse(String dataType) {
        String json = 'JSON.parse(_t)'
        String xml = "new DOMParser().parseFromString(_t,'application/xml')"
        switch (dataType) {
            case 'json': return json
            case 'xml': return xml
            case null:
            case '':
                return "((c=_r.headers.get('Content-Type'))=>/\\bjson\\b/.test(c)?${json}:/\\bxml\\b/.test(c)?${xml}:_t)()"
            default: return '_t'
        }
    }

    /** A single-quoted JavaScript string literal. */
    private static String js(String s) {
        "'" + s.encodeAsJavaScript() + "'"
    }
}
