<#-- Adapted from Dokka's header.ftl, Copyright JetBrains s.r.o., Apache-2.0. -->
<#import "source_set_selector.ftl" as source_set_selector>
<#macro display>
    <header class="navigation theme-dark" id="navigation-wrapper" role="banner">
        <@template_cmd name="pathToRoot">
            <a class="library-name--link" href="${pathToRoot}index.html" tabindex="1">
                <@template_cmd name="projectName">${projectName}</@template_cmd>
            </a>
        </@template_cmd>
        <button class="navigation-controls--btn navigation-controls--btn_toc ui-kit_mobile-only" id="toc-toggle"
                type="button">Toggle table of contents</button>
        <div class="navigation-controls--break ui-kit_mobile-only"></div>
        <div class="library-version" id="library-version"><@version/></div>
        <div class="navigation-controls">
            <@source_set_selector.display/>
            <#if homepageLink?has_content>
                <@template_cmd name="pathToRoot">
                    <a class="platform-tag native-like" href="${pathToRoot}${homepageLink}">
                        <#if homepageLink?starts_with("harmony/")>OpenHarmony<#else>通用 API</#if>
                    </a>
                </@template_cmd>
            </#if>
            <button class="navigation-controls--btn navigation-controls--btn_theme" id="theme-toggle-button"
                    type="button">Switch theme</button>
            <div class="navigation-controls--btn navigation-controls--btn_search" id="searchBar" role="button">Search in API</div>
        </div>
    </header>
</#macro>
