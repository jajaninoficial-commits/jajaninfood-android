from pathlib import Path

path = Path("app/src/main/java/id/jajaninfood/app/MainActivity.java")
source = path.read_text(encoding="utf-8")

call = "                    installMerchantLogoutGuard();\n"
if "installMerchantSidebarLock();" not in source:
    if call not in source:
        raise SystemExit("Tidak menemukan titik pemasangan sidebar lock di onPageFinished")
    source = source.replace(call, call + "                    installMerchantSidebarLock();\n", 1)

marker = "    private void installMerchantLogoutGuard() {"
method = r'''
    // Keep the merchant's left navigation drawer anchored to the viewport while
    // the page content scrolls. Existing visibility/transform styles are preserved.
    private void installMerchantSidebarLock() {
        if (webView == null) return;
        String script =
                "(function(){"
                + "if(window.__jajaninSidebarLockInstalled)return;"
                + "window.__jajaninSidebarLockInstalled=true;"
                + "function lock(){"
                + "var selectors=['#sidebar','.sidebar','.sidebar-container','aside','nav[aria-label]','[role=navigation]','[class*=sidebar]','[id*=sidebar]'];"
                + "var nodes=[];selectors.forEach(function(s){try{document.querySelectorAll(s).forEach(function(n){if(nodes.indexOf(n)<0)nodes.push(n);});}catch(e){}});"
                + "var vh=window.innerHeight||document.documentElement.clientHeight;"
                + "nodes.forEach(function(n){var r=n.getBoundingClientRect();var t=(n.innerText||n.textContent||'').toLowerCase();"
                + "if(r.left<35&&r.width>=150&&r.width<=420&&r.height>=vh*.45&&t.indexOf('beranda')!==-1){"
                + "n.style.setProperty('position','fixed','important');"
                + "n.style.setProperty('top','0','important');"
                + "n.style.setProperty('height','100vh','important');"
                + "n.style.setProperty('max-height','100vh','important');"
                + "n.style.setProperty('overflow-y','auto','important');"
                + "n.style.setProperty('overscroll-behavior','contain','important');"
                + "n.style.setProperty('-webkit-overflow-scrolling','touch','important');"
                + "}});}"
                + "lock();window.addEventListener('resize',lock,{passive:true});"
                + "var mo=new MutationObserver(function(){lock();});"
                + "if(document.documentElement)mo.observe(document.documentElement,{subtree:true,childList:true,attributes:true,attributeFilter:['class','style']});"
                + "})();";
        webView.evaluateJavascript(script, null);
    }

'''
if "private void installMerchantSidebarLock()" not in source:
    if marker not in source:
        raise SystemExit("Tidak menemukan titik sisip metode sidebar lock")
    source = source.replace(marker, method + marker, 1)

path.write_text(source, encoding="utf-8")
print("Merchant sidebar viewport lock patched.")
