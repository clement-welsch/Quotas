# Free and ad-free commitment

Quotas is free to use. It has no ads, Quotas subscriptions, in-app purchases,
or paid feature gates. Quotas does not provide a Codex entitlement:
authentication, eligibility, limits, and possible charges for a third-party
service are governed by that service.

## Candidate store wording

“Quotas is free and ad-free. It displays the Codex quotas available to your
own ChatGPT account. Third-party account eligibility and plan limits apply.”

This wording is proposed for review; nothing is published or changed in
Google Play by this pull request.

## Release verification

Run the pull request manifest check before building. It catches common
advertising SDK declarations, ad attribution permissions, and Play Billing
declarations. It is not a dependency, runtime, privacy, or full monetization
audit. Review all source and bundled dependencies for ads, payments, and
paid feature gates; inspect the final packaged Android manifest to catch
declarations added during packaging. Verify all app and widget paths on a
clean install and align the store and privacy disclosures with the actual
release before submitting. Public disclosures are tracked separately.
