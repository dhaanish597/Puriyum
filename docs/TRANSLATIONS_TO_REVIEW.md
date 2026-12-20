# Tamil strings to review

Machine-drafted Tamil that a native speaker must check before release. Source of truth Appendix A wins where a key exists there.

## M1 skeleton (`app/src/main/res/values-ta/strings.xml`)

| Key | English | Tamil draft |
|---|---|---|
| route_welcome | Welcome | வரவேற்பு |
| route_consent | Consent | ஒப்புதல் |
| route_choose_phrases | Choose phrases | சொற்றொடர்களைத் தேர்வு செய் |
| route_record | Record | பதிவு செய் |
| route_learning | Learning | கற்றுக்கொள்கிறது |
| route_quick_test | Quick test | விரைவுச் சோதனை |
| route_import_model | Import model | மாதிரியை இறக்குமதி செய் |
| route_speak | Speak | பேசு |
| route_did_you_mean | Did you mean | இதுவா சொன்னீர்கள் |
| route_medicine_check | Medicine check | மருந்து சரிபார்ப்பு |
| route_not_sure | Not sure | உறுதியாக இல்லை |
| route_conversation | Conversation | உரையாடல் |
| route_board | Phrase board | சொற்றொடர் பலகை |
| route_history | History | வரலாறு |
| route_privacy | Privacy | தனியுரிமை |
| route_caregiver_pin | Caregiver PIN | பராமரிப்பாளர் PIN |
| route_caregiver | Caregiver | பராமரிப்பாளர் |
| route_teach_phrase | Teach a phrase | சொற்றொடர் கற்பி |
| route_on_device_ai | On-device AI | சாதனத்திலேயே AI |

These are placeholder screen titles only. `app_name` uses the Tamil wordmark from Appendix A.

## T04 design system (`core/designsystem`, `core/ui`)

No string resources were added. Components take all text as parameters. The only Tamil in these modules is in `@Preview` functions (preview literals such as "தண்ணீர் வேணும்" copied from the prototype, and a few machine-drafted button and dialog labels). They are never shown to users, but a native speaker should still glance at them when the real strings for those screens are reviewed. All seed Tamil text needs native-speaker review before release.
