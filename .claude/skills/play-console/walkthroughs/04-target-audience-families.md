# audience · Target audience and content (Families)

**Source:** `PUBLISHING.md` Decisions ("Target audience: includes children under 13", decided
2026-11-27), `research/MONETIZATION.md` "Because the audience includes children", and
`.claude/skills/kids-compliance/references/google-play.md` (Families policy read 2026-11-28).

**Before step 1:** confirm nothing in the build changed what we'd declare (new permission, SDK,
network use, Play Games Services). If anything did, run `/kids-compliance launch` first.

## Steps

1. **Open the form.** Where: Monitor and improve → Policy and programs → App content → Target
   audience and content → Start / Manage (done forms are on the **Actioned** tab). You should see: a list of age groups.

2. **Pick the age groups.** The owner's decision (PUBLISHING.md Decisions; entered 2026-12-04):
   ```
   Ages 6-8, Ages 9-12, Ages 13-15, Ages 16-17
   ```
   Not 18 and over.
   Don't pick "Ages 5 and under" (Play says that band is for apps made for babies, toddlers and
   preschoolers, and should then be the only one). Record the chosen bands.

3. **Appeal to children.** If asked whether the store listing could unintentionally appeal to
   children: we target children, so answer that it is designed for them (the form's wording
   varies; read it out and confirm with the owner).

4. **Ads.** Where: Monitor and improve → Policy and programs → App content → Ads. Answer:
   ```
   No, my app does not contain ads
   ```
   (Decision 2026-11-27: no ads. No Families Self-Certified Ads SDK needed.)

5. **Families policy acknowledgement.** Accept the Families policy declarations shown. Before
   accepting, read each one out and confirm it's true of the build: no AAID/`AD_ID`, no location,
   no non-approved SDKs, appropriate content, legal compliance (COPPA, GDPR).

6. **Teacher Approved:** opt in, if the form offers it (LAUNCH.md decision 16); inclusion isn't
   guaranteed. Record the choice (it wasn't recorded on 2026-12-04: check it).

7. **Save and check the policy status.** You should see: Target audience and content marked
   complete, no policy warning.

Record: bands chosen, ads = no, Teacher Approved opted in or not, date.
