---
status: accepted
---
# Name lookups go to a disclosed external filtering resolver

The DNS filter sends name lookups to a disclosed external resolver (the Windows product uses Cloudflare for Families). The privacy rule becomes: Ruwano stores and uploads no history, URLs or images; domain lookups go to the disclosed resolver. Rejected: fully local classification (no maintained domain data, much more work for one developer).

Amended after research: the resolver does not do SafeSearch or YouTube Strict, so Ruwano performs those rewrites itself.
