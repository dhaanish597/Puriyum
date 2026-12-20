# Tamil strings to review

Machine-drafted Tamil strings that a native speaker must review before release.
Where a key appears in `PURIYUM_SOURCE_OF_TRUTH.md` Appendix A, Appendix A wins unless updated there.
Review `core/data/src/main/assets/phrases/seed_ta_v1.json` (37 seed phrases) at the same time.

Note: XML comments and `en_sub` helper strings are included verbatim for completeness.
No em dashes are used in this document.

## App module (`app/src/main/res/values-ta/strings.xml`)

Placeholder route titles from the M1 skeleton were replaced by feature screens in M6 to M8.
Current `app/src/main/res/values-ta/strings.xml` contains:

| Key | English | Tamil |
|---|---|---|
| `app_name` | Puriyum | புரியும் |

## Design system (`core/designsystem`, `core/ui`)

No string resources exist in these modules. Components accept all text as parameters.
Only `@Preview` functions contain sample Tamil literals, which are never shown to users.

## M6 Onboarding (`feature/onboarding/src/main/res/values-ta/strings.xml`, 137 keys)

Compare every entry against `PURIYUM_SOURCE_OF_TRUTH.md` Appendix A where applicable.

| Key | English | Tamil draft |
|---|---|---|
| `onboarding_back_cd` | Back | பின்செல் |
| `onboarding_step_label` | %1$d / %2$d | %1$d / %2$d |
| `onboarding_cancel` | Cancel | ரத்து |
| `onboarding_save` | Save | சேமி |
| `onboarding_medicine_tag` | MEDICINE | மருந்து |
| `onboarding_family_word_tag` | FAMILY | குடும்பம் |
| `onboarding_next` | Next | அடுத்து |
| `onboarding_skip` | Skip | தவிர் |
| `onboarding_try_again` | Try again | மீண்டும் முயற்சி |
| `onboarding_works_offline` | Works offline | இணையம் இன்றி இயங்கும் |
| `onboarding_version_label` | v0.1 prototype | v0.1 முன்மாதிரி |
| `onboarding_logo_glyph` | பு | பு |
| `onboarding_logo_cd` | Puriyum logo | புரியும் சின்னம் |
| `onboarding_app_name` | Puriyum | புரியும் |
| `onboarding_app_name_en_sub` | It will be understood | Puriyum |
| `onboarding_tagline` | Your words, understood the first time. | உங்கள் வார்த்தைகள், முதல் முறையிலேயே புரியும். |
| `onboarding_tagline_en_sub` | Your words, understood the first time. | Your words, understood the first time. |
| `onboarding_welcome_body` | Puriyum learns how you speak, on this phone, and says it clearly out loud. | நீங்கள் பேசும் விதத்தை இந்த போனிலேயே கற்றுக்கொண்டு, தெளிவாக தமிழில் சொல்லும். |
| `onboarding_choose_language` | Choose your language | மொழி |
| `onboarding_choose_language_en_sub` | Choose your language | Choose your language |
| `onboarding_lang_ta` | தமிழ் | தமிழ் |
| `onboarding_lang_en` | English | English |
| `onboarding_start_setup` | Start setup | தொடங்கலாம் |
| `onboarding_have_model` | I already have a voice model | என்னிடம் ஏற்கனவே குரல் மாதிரி உள்ளது |
| `onboarding_consent_title` | Your voice stays on this phone | உங்கள் குரல் இந்த போனிலேயே இருக்கும் |
| `onboarding_consent_title_en_sub` | Your voice stays on this phone | Your voice stays on this phone |
| `onboarding_consent_sub` | Nothing is uploaded, ever. You can delete it at any time. | எதுவும் பதிவேற்றப்படாது. எப்போது வேண்டுமானாலும் நீக்கலாம். |
| `onboarding_reassure_record_title` | Recorded on the phone | போனிலேயே பதிவு செய்யப்படும் |
| `onboarding_reassure_record_body` | You say about 30 phrases, twice each. | சுமார் 30 சொற்றொடர்களை தலா 2 முறை கூறுங்கள். |
| `onboarding_learned_ai_chip` | Learned on the AI chip | AI சிப்பில் கற்றுக்கொள்ளப்படும் |
| `onboarding_learned_this_phone` | Learned on this phone | இந்த போனிலேயே கற்றுக்கொள்ளப்படும் |
| `onboarding_reassure_learn_body` | Your personal model is built right here, in minutes. | உங்கள் தனிப்பட்ட மாதிரி சில நிமிடங்களில் இங்கேயே உருவாக்கப்படும். |
| `onboarding_reassure_delete_title` | You can delete it anytime | எப்போது வேண்டுமானாலும் நீக்கலாம் |
| `onboarding_reassure_delete_body` | One tap removes every recording and the model. | ஒரே தட்டில் அனைத்து பதிவுகளும் மாதிரியும் நீங்கும். |
| `onboarding_who_setup` | Who is setting up today? | இன்று யார் அமைக்கிறார்கள்? |
| `onboarding_who_setup_en_sub` | Who is setting up today? | Who is setting up today? |
| `onboarding_who_self` | Myself | நானே |
| `onboarding_who_self_en_sub` | Myself | Myself |
| `onboarding_who_therapist` | With therapist | தெரபிஸ்ட் |
| `onboarding_who_therapist_en_sub` | With therapist | With therapist |
| `onboarding_who_family` | With family | குடும்பம் |
| `onboarding_who_family_en_sub` | With family | With family |
| `onboarding_name_label` | What should Puriyum call you? (optional) | புரியும் உங்களை என்னவென்று அழைக்க வேண்டும்? (விருப்பம்) |
| `onboarding_name_hint` | Your name | உங்கள் பெயர் |
| `onboarding_consent_check` | I agree to record my voice for my own use. I can stop or delete it at any time. | என் குரலை பதிவு செய்ய ஒப்புக்கொள்கிறேன். |
| `onboarding_consent_check_en_sub` | I agree to record my voice for my own use. I can stop or delete it at any time. | I agree to record my voice for my own use. I can stop or delete it at any time. |
| `onboarding_consent_continue` | I agree, continue | ஒப்புக்கொள்கிறேன் |
| `onboarding_choose_title` | Phrases you say every day | தினமும் சொல்லும் வார்த்தைகள் |
| `onboarding_choose_title_en_sub` | Phrases you say every day | Phrases you say every day |
| `onboarding_choose_sub` | Pick the phrases you say most. Your therapist can help. | நீங்கள் அதிகம் பேசும் சொற்றொடர்களைத் தேர்ந்தெடுங்கள். தெரபிஸ்ட் உதவலாம். |
| `onboarding_category_all` | All | எல்லாம் |
| `onboarding_add_own` | + My own phrase | + என் சொந்த சொற்றொடர் |
| `onboarding_add_family_word` | + Family-only word | + குடும்பச் சொல் |
| `onboarding_picked_counter` | %1$d / %2$d phrases picked | %1$d / %2$d சொற்றொடர்கள் தேர்வு |
| `onboarding_pick_minimum` | Pick at least %1$d phrases to start | தொடங்க குறைந்தது %1$d சொற்றொடர்களைத் தேர்வு செய்க |
| `onboarding_pick_max_reached` | Maximum of %1$d phrases reached | அதிகபட்சம் %1$d சொற்றொடர்கள் மட்டும் |
| `onboarding_start_recording` | Start recording | பதிவு தொடங்கலாம் |
| `onboarding_seed_error` | Could not load default phrases. Please try again. | இயல்பு சொற்றொடர்களை ஏற்ற முடியவில்லை. மீண்டும் முயற்சி செய்க. |
| `onboarding_custom_dialog_title` | Add your own phrase | உங்கள் சொந்த சொற்றொடர் |
| `onboarding_custom_ta_label` | Phrase in Tamil (required) | தமிழ் சொற்றொடர் (கட்டாயம்) |
| `onboarding_custom_en_label` | Meaning in English (optional) | ஆங்கிலப் பொருள் (விருப்பம்) |
| `onboarding_custom_category_label` | Category | பிரிவு |
| `onboarding_custom_critical_toggle` | This is about medicine, pain or an emergency | இது மருந்து, வலி அல்லது அவசரம் பற்றியது |
| `onboarding_family_dialog_title` | Add a family-only word | குடும்பச் சொல் சேர்க்க |
| `onboarding_family_word_label` | Your word or sound (required) | உங்கள் சொல் அல்லது ஒலி (கட்டாயம்) |
| `onboarding_family_meaning_ta_label` | Meaning in Tamil (required) | தமிழ் பொருள் (கட்டாயம்) |
| `onboarding_family_meaning_en_label` | Meaning in English (optional) | ஆங்கிலப் பொருள் (விருப்பம்) |
| `onboarding_required_field_error` | Please fill in the required fields. | கட்டாயப் புலங்களை நிரப்பவும். |
| `onboarding_record_progress` | Phrase %1$d of %2$d · about %3$d min left | சொற்றொடர் %1$d / %2$d · சுமார் %3$d நிமிடம் |
| `onboarding_record_critical_note` | Always confirmed before speaking | பேசுவதற்கு முன் எப்போதும் உறுதிப்படுத்தப்படும் |
| `onboarding_record_say_twice` | Say it your way, 2 times | உங்கள் பாணியில் 2 முறை சொல்லுங்கள் |
| `onboarding_record_say_twice_en_sub` | Say it your way, 2 times | Say it your way, 2 times |
| `onboarding_record_say_three` | Say it your way, 3 times | உங்கள் பாணியில் 3 முறை சொல்லுங்கள் |
| `onboarding_record_say_three_en_sub` | Say it your way, 3 times | Say it your way, 3 times |
| `onboarding_record_reassure` | No need to say it clearly. Puriyum learns the way you say it. | தெளிவாக சொல்லத் தேவையில்லை. நீங்கள் சொல்லும் விதத்தையே புரியும் கற்றுக்கொள்ளும். |
| `onboarding_take_label` | Take %1$d | பதிவு %1$d |
| `onboarding_listening` | Listening… | கேட்கிறது… |
| `onboarding_listening_en_sub` | Listening… | Listening… |
| `onboarding_mic_start_cd` | Start recording | பதிவு தொடங்கு |
| `onboarding_mic_stop_cd` | Stop recording | பதிவை நிறுத்து |
| `onboarding_waveform_cd` | Live voice level | நேரடி குரல் அளவு |
| `onboarding_record_again` | Record again | மீண்டும் பதிவு |
| `onboarding_next_phrase` | Next phrase | அடுத்த சொற்றொடர் |
| `onboarding_finish_recording` | Start learning | கற்கத் தொடங்கு |
| `onboarding_perm_title` | Microphone access needed | மைக்ரோஃபோன் அனுமதி தேவை |
| `onboarding_perm_body` | Puriyum needs the microphone to record your phrases. Everything stays on this phone. | உங்கள் சொற்றொடர்களைப் பதிவு செய்ய மைக்ரோஃபோன் அனுமதி தேவை. அனைத்தும் இந்த போனிலேயே இருக்கும். |
| `onboarding_open_settings` | Open settings | அமைப்புகளைத் திற |
| `onboarding_allow_mic` | Allow microphone | அனுமதி வழங்கு |
| `onboarding_low_storage` | Less than 50 MB of storage is free. Free up space to record. | 50 MB-க்குக் குறைவான சேமிப்பு இடம் உள்ளது. இடம் காலி செய்து மீண்டும் முயற்சிக்கவும். |
| `onboarding_mic_unavailable` | Could not start the microphone. Please try again. | மைக்ரோஃபோனைத் தொடங்க முடியவில்லை. மீண்டும் முயற்சிக்கவும். |
| `onboarding_mic_interrupted` | Recording was interrupted. Please try once more. | பதிவு தடைபட்டது. மீண்டும் ஒருமுறை முயற்சிக்கவும். |
| `onboarding_save_failed` | Could not save that recording. Please try again. | அந்தப் பதிவைச் சேமிக்க முடியவில்லை. மீண்டும் முயற்சிக்கவும். |
| `take_too_short` | I didn't hear anything. Hold the phone closer. | ஒன்றும் கேட்கவில்லை. போனை அருகில் பிடிக்கவும். |
| `take_too_long` | A bit long. Try keeping it under 6 seconds. | சற்று நீளமாக உள்ளது. 6 வினாடிகளுக்குள் சொல்லுங்கள். |
| `take_too_quiet` | A bit quiet. Try once more, closer to the phone. | குரல் சற்று மெதுவாக உள்ளது. போனை அருகில் பிடித்து மீண்டும் கூறுங்கள். |
| `take_clipped` | A bit too loud. Hold the phone slightly further back. | குரல் சற்று அதிக சத்தமாக உள்ளது. போனை சற்று தள்ளிப் பிடிக்கவும். |
| `take_inconsistent` | This sounded quite different from Take 1. You can keep it or record again. | இது முதல் பதிவிலிருந்து வேறுபட்டு உள்ளது. வைத்திருக்கலாம் அல்லது மீண்டும் பதிவு செய்யலாம். |
| `onboarding_learning_title` | Learning your voice | உங்கள் குரலை கற்றுக்கொள்கிறது |
| `onboarding_learning_title_en_sub` | Learning your voice, on this phone | Learning your voice, on this phone |
| `onboarding_learning_sub_ai_chip` | On the AI chip, no internet | AI சிப்பில், இணையம் இல்லை |
| `onboarding_learning_sub_this_phone` | All on this phone, no internet | இந்த போனிலேயே, இணையம் இல்லை |
| `onboarding_learning_progress_cd` | Learning %1$d percent done | %1$d சதவீதம் கற்றுக்கொள்ளப்பட்டது |
| `onboarding_airplane_on` | Airplane mode on. Nothing leaves the phone. | விமானப் பயன்முறை இயக்கத்தில் உள்ளது. எதுவும் போனை விட்டு வெளியேறாது. |
| `onboarding_airplane_off` | Works without internet. Nothing leaves the phone. | இணையம் இன்றி இயங்கும். எதுவும் போனை விட்டு வெளியேறாது. |
| `onboarding_stage_step` | Step %1$d of %2$d | படி %1$d / %2$d |
| `onboarding_stage_done` | Done | முடிந்தது |
| `onboarding_stage_now` | Now | இப்போது |
| `onboarding_stage_pending` | Waiting | காத்திருக்கிறது |
| `onboarding_stage_load_title` | Reading your %1$d recordings | உங்கள் %1$d பதிவுகளைப் படிக்கிறது |
| `onboarding_stage_load_sub` | %1$d phrases selected | %1$d சொற்றொடர்கள் தேர்வு |
| `onboarding_stage_encode_title` | Turning sound into patterns | ஒலியை வடிவங்களாக மாற்றுகிறது |
| `onboarding_stage_encode_sub_ai_chip` | Speech encoder on the AI chip | AI சிப்பில் பேச்சு குறியாக்கி |
| `onboarding_stage_encode_sub_this_phone` | Speech encoder on this phone | இந்த போனில் பேச்சு குறியாக்கி |
| `onboarding_stage_train_title` | Building your personal model | உங்கள் தனிப்பட்ட மாதிரியை உருவாக்குகிறது |
| `onboarding_stage_train_sub` | Trained on this phone, no cloud | இந்த போனிலேயே பயிற்சி, கிளவுட் இல்லை |
| `onboarding_stage_validate_title` | Checking every phrase | ஒவ்வொரு சொற்றொடரையும் சரிபார்க்கிறது |
| `onboarding_stage_validate_sub` | Weak phrases get flagged for a re-record | பலவீனமான சொற்றொடர்கள் மீண்டும் பதிவு செய்யக் குறிக்கப்படும் |
| `onboarding_weak_summary` | %1$d phrases need one more try | %1$d சொற்றொடர்களுக்கு மேலும் ஒரு முயற்சி தேவை |
| `onboarding_fix_now` | Fix now | இப்போதே சரிசெய் |
| `onboarding_learning_try` | Try 5 test phrases | 5 சோதனை சொற்றொடர்கள் |
| `onboarding_learning_error_title` | Could not finish learning | கற்றலை முடிக்க முடியவில்லை |
| `onboarding_learning_error_body` | Your recordings are safe. Please try again. | உங்கள் பதிவுகள் பாதுகாப்பாக உள்ளன. மீண்டும் முயற்சிக்கவும். |
| `onboarding_learning_not_enough` | Record at least 2 phrases with 2 takes each to build your model. | மாதிரியை உருவாக்க குறைந்தது 2 சொற்றொடர்களுக்கு தலா 2 பதிவுகள் தேவை. |
| `onboarding_back_to_record` | Go back to recording | பதிவுக்குத் திரும்பு |
| `onboarding_qt_title` | Quick test | விரைவுச் சோதனை |
| `onboarding_qt_title_en_sub` | Try your new voice model | Try your new voice model |
| `onboarding_qt_progress` | %1$d of %2$d | %1$d / %2$d |
| `onboarding_qt_prompt` | Say this phrase: | இந்த சொற்றொடரைக் கூறுங்கள்: |
| `onboarding_qt_checking` | Checking… | சரிபார்க்கிறது… |
| `onboarding_qt_matched` | Understood first time | முதல் முறையிலேயே புரிந்தது |
| `onboarding_qt_missed` | Did not match that time | இந்த முறை பொருந்தவில்லை |
| `onboarding_qt_heard` | Heard: %1$s | கேட்டது: %1$s |
| `onboarding_qt_no_model` | No voice model is ready yet. Please train your model first. | குரல் மாதிரி இன்னும் தயாராக இல்லை. முதலில் பயிற்சி அளிக்கவும். |
| `onboarding_qt_ready_title` | You're ready | நீங்கள் தயார் |
| `onboarding_qt_ready_title_en_sub` | You're ready | You're ready |
| `onboarding_qt_summary` | %1$d of %2$d understood first time | %2$d-இல் %1$d முதல் முறையிலேயே புரிந்தது |
| `onboarding_qt_finish` | Start using Puriyum | புரியுமைப் பயன்படுத்தத் தொடங்கு |

## M7 Speak (`feature/speak/src/main/res/values-ta/strings.xml`, 102 keys)

Compare every entry against `PURIYUM_SOURCE_OF_TRUTH.md` Appendix A where applicable.

| Key | English | Tamil draft |
|---|---|---|
| `speak_back_cd` | Back | பின்செல் |
| `speak_close_cd` | Close | மூடு |
| `speak_nav_speak` | Speak | பேசு |
| `speak_nav_phrases` | Phrases | சொற்றொடர் |
| `speak_nav_history` | History | வரலாறு |
| `speak_nav_privacy` | Privacy | தனியுரிமை |
| `speak_tag_medicine` | MEDICINE | மருந்து |
| `speak_tag_phrase` | PHRASE | வாக்கியம் |
| `speak_tag_confirm` | CONFIRM | உறுதி |
| `speak_waveform_cd` | Live voice level | நேரடி குரல் அளவு |
| `speak_caregiver_cd` | Therapist and family | தெரபிஸ்ட் மற்றும் குடும்பம் |
| `speak_hello` | Hello | வணக்கம் |
| `speak_hello_name` | Hello, %1$s | வணக்கம், %1$s |
| `speak_offline_ready` | Offline ready | ஆஃப்லைனில் தயார் |
| `speak_phrases_learned` | %1$d phrases learned | %1$d வாக்கியங்கள் கற்றது |
| `speak_tts_missing_banner` | Tamil voice not installed. Puriyum will speak English until you install it. | தமிழ் குரல் நிறுவப்படவில்லை. நிறுவும் வரை Puriyum ஆங்கிலத்தில் பேசும். |
| `speak_tts_install` | Install Tamil voice | தமிழ் குரலை நிறுவு |
| `speak_tap_to_speak` | Tap to speak | பேசுங்கள் |
| `speak_tap_to_speak_en_sub` | Tap to speak | Tap to speak |
| `speak_listening` | Listening… | கேட்கிறது… |
| `speak_listening_en_sub` | Listening… | Listening… |
| `speak_im_done` | I'm done | முடிந்தது |
| `speak_mic_start_cd` | Start listening | கேட்கத் தொடங்கு |
| `speak_mic_stop_cd` | Stop listening | கேட்பதை நிறுத்து |
| `speak_helper` | Tap and speak your way. Puriyum shows what it heard before it says anything. | தட்டி உங்கள் பாணியில் பேசுங்கள். பேசும் முன் Puriyum கேட்டதை காட்டும். |
| `speak_checking` | Checking… | சரிபார்க்கிறது… |
| `speak_too_short` | I didn't hear anything. Hold the phone closer. | எதுவும் கேட்கவில்லை. போனை அருகில் பிடியுங்கள். |
| `speak_no_model` | Your voice model is not ready yet. Use the phrase board or finish setup. | உங்கள் குரல் மாதிரி இன்னும் தயாராகவில்லை. பலகையை பயன்படுத்தவும் அல்லது அமைப்பை முடிக்கவும். |
| `speak_mic_unavailable` | Microphone is busy right now. Try again in a moment. | மைக்ரோஃபோன் இப்போது பயன்பாட்டில் உள்ளது. சற்று நேரம் கழித்து முயலுங்கள். |
| `speak_mic_interrupted` | Recording stopped. Tap the mic to try again. | பதிவு நின்றது. மீண்டும் முயல தட்டுங்கள். |
| `speak_perm_title` | Microphone access needed | மைக்ரோஃபோன் அனுமதி தேவை |
| `speak_perm_body` | Puriyum needs the microphone to hear you. Everything stays on this phone. | உங்கள் குரலை கேட்க மைக்ரோஃபோன் அனுமதி தேவை. எல்லாம் இந்த போனிலேயே இருக்கும். |
| `speak_open_settings` | Open settings | அமைப்புகளைத் திற |
| `speak_grant_permission` | Allow microphone | மைக்ரோஃபோன் அனுமதி |
| `speak_said_often` | Said often | அடிக்கடி சொல்வது |
| `speak_all_phrases` | All phrases | எல்லாம் |
| `speak_all_phrases_en_sub` | All phrases | All phrases |
| `speak_heard_you_title` | I heard | நான் கேட்டது |
| `speak_heard_you_title_en_sub` | I heard | I heard |
| `speak_say_it` | Say it | சொல்லு |
| `speak_not_this_one` | Not this one | இது இல்லை |
| `speak_dym_title` | Did you mean this? | இதுவா சொன்னீங்க? |
| `speak_dym_title_en_sub` | Did you mean this? | Did you mean this? |
| `speak_dym_sub` | Tap the right one. | சரியானதை தட்டுங்கள். |
| `speak_dym_strong` | Strong match | வலுவான பொருத்தம் |
| `speak_dym_possible` | Possible | இருக்கலாம் |
| `speak_dym_unlikely` | Unlikely | குறைவான வாய்ப்பு |
| `speak_dym_note` | Puriyum only speaks after you choose. It never guesses out loud. | நீங்கள் தேர்ந்தெடுத்த பின்னரே Puriyum பேசும். யூகித்து பேசாது. |
| `speak_dym_none` | None of these | இவற்றில் எதுவும் இல்லை |
| `speak_dym_empty` | No close matches were found. Nothing was said out loud. | நெருக்கமான பொருத்தம் கிடைக்கவில்லை. எதுவும் சத்தமாக சொல்லப்படவில்லை. |
| `speak_med_header` | SAFETY CHECK | பாதுகாப்பு சோதனை |
| `speak_med_title` | This is about medicine. Please confirm. | மருந்து பற்றியது. உறுதி செய்யுங்கள். |
| `speak_med_title_en_sub` | This is about medicine. Please confirm. | This is about medicine. Please confirm. |
| `speak_med_will_say` | Puriyum will say | Puriyum சொல்லப்போவது |
| `speak_med_calm_note` | Clear voice, at a calm speed | தெளிவான குரலில், அமைதியான வேகத்தில் |
| `speak_med_warning` | Medicine, pain and emergency phrases always wait for your tap. A wrong word here could hurt you. | மருந்து, வலி, அவசர வாக்கியங்கள் உங்கள் தட்டலுக்குப் பிறகே பேசப்படும். தவறான வார்த்தை ஆபத்தானது. |
| `speak_med_yes` | Yes, say it | ஆமாம், சொல்லு |
| `speak_med_no` | No, go back | இல்லை |
| `speak_conv_title` | Conversation | உரையாடல் |
| `speak_conv_sub` | Both voices handled on this phone | இரண்டு குரல்களும் இந்த போனிலேயே |
| `speak_conv_for_person` | FOR THE PERSON IN FRONT OF YOU | உங்கள் முன் இருப்பவருக்காக |
| `speak_conv_show_them` | Show them | காட்டுங்கள் |
| `speak_conv_back_to_chat` | Back to chat | திரும்பு |
| `speak_conv_rotate_cd` | Rotate text 180 degrees | உரையை 180 டிகிரி சுழற்று |
| `speak_conv_you_confirmed` | Spoken aloud · you confirmed | சத்தமாக சொல்லப்பட்டது · உறுதி செய்தீர்கள் |
| `speak_conv_them_caption` | Them · live caption | அவர்கள் · நேரடி எழுத்து |
| `speak_conv_listening_them` | Listening to them, offline | அவர்களை கேட்கிறது, ஆஃப்லைன் |
| `speak_conv_caption_missing` | Live captions need the phone's offline Tamil speech pack. | நேரடி எழுத்திற்கு போனின் ஆஃப்லைன் தமிழ் பேச்சு தொகுப்பு தேவை. |
| `speak_conv_caption_unavailable` | Live captions are not available on this phone. Quick replies still work. | இந்த போனில் நேரடி எழுத்து இல்லை. விரைவு பதில்கள் வேலை செய்யும். |
| `speak_conv_caption_how_to` | How to turn on | எப்படி இயக்குவது |
| `speak_conv_caption_help` | Open Settings, then System, Languages, and On-device speech recognition to download Tamil. | அமைப்புகள் → சிஸ்டம் → மொழிகள் → சாதன பேச்சு அறிதல் திறந்து தமிழை பதிவிறக்கவும். |
| `speak_conv_quick_reply_title` | Quick reply | விரைவு பதில் |
| `speak_conv_quick_yes_ta` | ஆமாம் | ஆமாம் |
| `speak_conv_quick_yes_en` | Yes | Yes |
| `speak_conv_quick_no_ta` | இல்லை | இல்லை |
| `speak_conv_quick_no_en` | No | No |
| `speak_conv_quick_wait_ta` | இருங்க | இருங்க |
| `speak_conv_quick_wait_en` | Please wait | Please wait |
| `speak_conv_quick_thanks_ta` | நன்றி | நன்றி |
| `speak_conv_quick_thanks_en` | Thank you | Thank you |
| `speak_conv_speak_again` | Speak again | பேசுங்கள் |
| `speak_ns_banner` | Nothing was said out loud | எதுவும் சத்தமாக சொல்லப்படவில்லை |
| `speak_ns_title` | Not clear. Try once more? | சரியா புரியலை. இன்னொரு முறை? |
| `speak_ns_title_en_sub` | Not clear. Try once more? | Not clear. Try once more? |
| `speak_ns_body` | I didn't catch that clearly, so I stayed quiet. Puriyum never guesses out loud. | தெளிவாக கேட்கவில்லை, அதனால் அமைதியாக இருந்தேன். Puriyum யூகித்து பேசாது. |
| `speak_ns_again_title` | Say it again | மீண்டும் சொல்லுங்கள் |
| `speak_ns_again_sub` | Slowly is fine | மெதுவாக சொல்லலாம் |
| `speak_ns_board_title` | Tap the board | தொட்டு சொல்லுங்கள் |
| `speak_ns_board_sub` | Pick a phrase instead | பலகையிலிருந்து தேர்ந்தெடுக்கவும் |
| `speak_ns_teach_title` | New phrase | புதிய வார்த்தை |
| `speak_ns_teach_sub` | Teach this one later | பின்னர் கற்றுக்கொடுக்கலாம் |
| `speak_ns_teach_saved` | Saved to teach later. | பின்னர் கற்றுக்கொடுக்க சேமிக்கப்பட்டது. |
| `speak_ns_teach_unavailable` | Could not save this recording to teach later. | இந்த பதிவை சேமிக்க முடியவில்லை. |
| `speak_board_title` | Phrase board | வார்த்தை பலகை |
| `speak_board_title_en_sub` | Phrase board | Phrase board |
| `speak_board_sub` | Tired today? Tap and Puriyum says it. | சோர்வாக உள்ளதா? தட்டுங்கள், Puriyum சொல்லும். |
| `speak_board_status_idle` | Tap any phrase to say it | சொல்ல எந்த வாக்கியத்தையும் தட்டுங்கள் |
| `speak_board_status_saying` | Saying: %1$s | சொல்கிறது: %1$s |
| `speak_board_status_confirm` | Confirm first: %1$s | முதலில் உறுதி: %1$s |
| `speak_board_status_error` | Could not play audio. Check volume and voice settings. | ஒலியை இயக்க முடியவில்லை. ஒலி அளவை சரிபார்க்கவும். |
| `speak_board_all` | All | எல்லாம் |
| `speak_board_empty` | No phrases in this category yet. | இந்த பிரிவில் வாக்கியங்கள் இல்லை. |

## M8 Care (`feature/care/src/main/res/values-ta/strings.xml`, 219 keys)

Compare every entry against `PURIYUM_SOURCE_OF_TRUTH.md` Appendix A where applicable.

| Key | English | Tamil draft |
|---|---|---|
| `care_back_cd` | Back | பின்செல் |
| `care_delete` | Delete | நீக்கு |
| `care_cancel` | Cancel | ரத்து செய் |
| `care_keep` | Keep | வைத்திரு |
| `care_done` | Done | முடிந்தது |
| `care_nav_speak` | Speak | பேசு |
| `care_nav_phrases` | Phrases | சொற்றொடர்கள் |
| `care_nav_history` | History | வரலாறு |
| `care_nav_privacy` | Privacy | தனியுரிமை |
| `care_tag_medicine` | MEDICINE | மருந்து |
| `care_tag_spoken` | Spoken | பேசியது |
| `care_tag_confirmed` | Confirmed | உறுதி செய்தது |
| `care_tag_stayed_quiet` | Stayed quiet | அமைதியாக இருந்தது |
| `care_tag_board` | From board | பலகையிலிருந்து |
| `care_tag_quick_reply` | Quick reply | விரைவு பதில் |
| `care_waveform_cd` | Live voice level | நேரடி குரல் அளவு |
| `care_pin_title_unlock` | Enter caregiver PIN | பராமரிப்பாளர் PIN உள்ளிடவும் |
| `care_pin_title_unlock_en_sub` | Enter caregiver PIN | Enter caregiver PIN |
| `care_pin_title_create` | Create a 4-digit PIN | 4 இலக்க PIN உருவாக்கவும் |
| `care_pin_title_create_en_sub` | Create a 4-digit PIN | Create a 4-digit PIN |
| `care_pin_title_confirm` | Confirm your PIN | உங்கள் PIN ஐ உறுதிப்படுத்தவும் |
| `care_pin_title_confirm_en_sub` | Confirm your PIN | Confirm your PIN |
| `care_pin_sub_unlock` | Keeps settings and teaching tools protected. | அமைப்புகள் மற்றும் கற்பித்தல் கருவிகளைப் பாதுகாக்கிறது. |
| `care_pin_sub_create` | Used to open therapist and family tools. | தெரபிஸ்ட் மற்றும் குடும்பக் கருவிகளைத் திறக்கப் பயன்படுகிறது. |
| `care_pin_sub_confirm` | Enter the same 4 digits again. | அதே 4 இலக்கங்களை மீண்டும் உள்ளிடவும். |
| `care_pin_dots_cd` | %1$d of 4 digits entered | 4 இலக்கங்களில் %1$d உள்ளிடப்பட்டது |
| `care_pin_backspace_cd` | Delete last digit | கடைசி இலக்கத்தை நீக்கு |
| `care_pin_wrong_count` | Wrong PIN (%1$d of %2$d tries). | தவறான PIN (%1$d / %2$d முயற்சிகள்). |
| `care_pin_mismatch` | PINs did not match. Try again. | PIN பொருந்தவில்லை. மீண்டும் முயற்சிக்கவும். |
| `care_pin_locked` | Too many wrong tries. Wait %1$d s. | பல தவறான முயற்சிகள். %1$d வினாடிகள் காத்திருக்கவும். |
| `care_pin_forgot` | Forgot PIN? Go to Privacy and use Delete everything to start over. | PIN மறந்துவிட்டதா? தனியுரிமைக்கு சென்று அனைத்தையும் நீக்கி மீண்டும் தொடங்கவும். |
| `care_pin_go_privacy` | Open Privacy | தனியுரிமையைத் திற |
| `care_title` | Therapist and family | தெரபிஸ்ட் மற்றும் குடும்பம் |
| `care_title_en_sub` | Therapist and family | Therapist and family |
| `care_header_locked` | PIN locked · %1$s's voice model | PIN பூட்டப்பட்டது · %1$s குரல் மாதிரி |
| `care_header_locked_default` | PIN locked · personal voice model | PIN பூட்டப்பட்டது · தனிப்பட்ட குரல் மாதிரி |
| `care_stat_learned` | phrases learned | கற்றுக்கொண்ட சொற்றொடர்கள் |
| `care_stat_good` | understood well | நன்றாகப் புரிந்தது |
| `care_stat_weak` | need practice | பயிற்சி தேவை |
| `care_weak_heading` | Re-record these to improve them | மேம்படுத்த இவற்றை மீண்டும் பதிவு செய்யுங்கள் |
| `care_weak_empty` | All learned phrases are working well. | கற்றுக்கொண்ட அனைத்து சொற்றொடர்களும் நன்றாக உள்ளன. |
| `care_weak_confused` | mixed up with \"%1$s\" | \"%1$s\" உடன் குழப்பம் |
| `care_weak_few_takes` | too few takes | மிகக் குறைவான பதிவுகள் |
| `care_weak_low_margin` | low margin | குறைந்த இடைவெளி |
| `care_weak_often_repeated` | often repeated | அடிக்கடி மீண்டும் கேட்கப்பட்டது |
| `care_rerecord` | Re-record | மீண்டும் பதிவு |
| `care_add_heading` | Add to the model | மாதிரியில் சேர்க்கவும் |
| `care_teach_new_title` | Teach a new phrase | புதிய சொற்றொடர் கற்பி |
| `care_teach_new_sub` | Learns in under a minute, on the phone | ஒரு நிமிடத்தில் இந்த போனிலேயே கற்றுக்கொள்ளும் |
| `care_family_word_title` | Add a family-only word | குடும்பத்திற்கு மட்டும் தெரிந்த சொல் |
| `care_family_word_sub` | Their own word for water, pain or home | தண்ணீர், வலி அல்லது வீட்டிற்கு அவர்களது சொல் |
| `care_week_chart_title` | Phrases spoken this week | இந்த வாரம் பேசிய சொற்றொடர்கள் |
| `care_week_chart_cd` | Spoken phrases for the last 7 days, total %1$d | கடந்த 7 நாட்களில் பேசியவை, மொத்தம் %1$d |
| `care_day_mon` | M | தி |
| `care_day_tue` | T | செ |
| `care_day_wed` | W | பு |
| `care_day_thu` | T | வி |
| `care_day_fri` | F | வெ |
| `care_day_sat` | S | ச |
| `care_day_sun` | S | ஞா |
| `care_inbox_heading` | To teach inbox | கற்பிக்க வேண்டியவை |
| `care_inbox_empty` | No saved recordings waiting. | காத்திருக்கும் பதிவுகள் இல்லை. |
| `care_inbox_item_title` | Saved recording | சேமித்த பதிவு |
| `care_inbox_teach` | Teach | கற்பி |
| `care_inbox_delete_cd` | Delete saved recording | சேமித்த பதிவை நீக்கு |
| `care_settings_heading` | Settings | அமைப்புகள் |
| `care_setting_speech_rate` | Speech speed: %1$s× | பேச்சு வேகம்: %1$s× |
| `care_setting_voice_output` | Voice output | குரல் வெளியீடு |
| `care_voice_tamil_tts` | Tamil voice | தமிழ் குரல் |
| `care_voice_family` | Family voice | குடும்பக் குரல் |
| `care_setting_dwell` | Dwell-to-select | தொட்டு காத்திருந்து தேர்வு |
| `care_setting_dwell_sub` | Hold a finger on any button to select it. | எந்த பொத்தானையும் தேர்வு செய்ய விரலை அழுத்திப் பிடிக்கவும். |
| `care_setting_dwell_delay` | Hold delay: %1$d ms | காத்திருக்கும் நேரம்: %1$d ms |
| `care_setting_auto_delete` | Auto-delete history after 30 days | 30 நாட்களுக்குப் பிறகு வரலாற்றை தானாக நீக்கு |
| `care_setting_nnapi` | Allow NNAPI (Android 15+) | NNAPI அனுமதி (Android 15+) |
| `care_setting_nnapi_sub` | Optional hardware acceleration. Restart app after changing. | விருப்ப வன்பொருள் வேகமாக்கம். மாற்றிய பிறகு செயலியை மீண்டும் திறக்கவும். |
| `care_export_button` | Move model to another phone | மாதிரியை வேறு போனுக்கு நகர்த்தவும் |
| `care_export_working` | Creating encrypted file… | மறைகுறியாக்கப்பட்ட கோப்பு உருவாக்கப்படுகிறது… |
| `care_export_code_title` | Pairing code | இணைப்புக் குறியீடு |
| `care_export_code_body` | Enter this 6-digit code on the other phone when importing the .puriyum file. | .puriyum கோப்பை இறக்குமதி செய்யும்போது மற்ற போனில் இந்த 6 இலக்கக் குறியீட்டை உள்ளிடவும். |
| `care_export_share` | Share file | கோப்பைப் பகிர் |
| `care_export_no_provider` | File saved in app cache (%1$s). Sharing requires FileProvider setup. | கோப்பு கேஷில் சேமிக்கப்பட்டது (%1$s). பகிர FileProvider அமைப்பு தேவை. |
| `care_export_error_empty` | There are no phrases to export yet. | ஏற்றுமதி செய்ய சொற்றொடர்கள் எதுவும் இல்லை. |
| `care_export_error_failed` | Could not create the export file. Please try again. | ஏற்றுமதி கோப்பை உருவாக்க முடியவில்லை. மீண்டும் முயற்சிக்கவும். |
| `care_teach_title_new` | Teach a new phrase | புதிய சொற்றொடர் கற்பி |
| `care_teach_title_new_en_sub` | Teach a new phrase | Teach a new phrase |
| `care_teach_title_family` | Add a family-only word | குடும்பத்திற்கு மட்டும் தெரிந்த சொல் |
| `care_teach_title_family_en_sub` | Add a family-only word | Add a family-only word |
| `care_teach_title_rerecord` | Re-record phrase | மீண்டும் பதிவு செய் |
| `care_teach_title_rerecord_en_sub` | Re-record phrase | Re-record phrase |
| `care_teach_ta_label` | Phrase in Tamil (required) | தமிழில் சொற்றொடர் (கட்டாயம்) |
| `care_teach_en_label` | Meaning in English (optional) | ஆங்கிலப் பொருள் (விருப்பம்) |
| `care_teach_family_word_label` | Their word or sound (required) | அவர்களது சொல் அல்லது ஒலி (கட்டாயம்) |
| `care_teach_family_meaning_ta` | Meaning in Tamil (required) | தமிழில் பொருள் (கட்டாயம்) |
| `care_teach_family_meaning_en` | Meaning in English (optional) | ஆங்கிலப் பொருள் (விருப்பம்) |
| `care_teach_category_label` | Category | வகை |
| `care_teach_critical_label` | This is about medicine, pain or an emergency | இது மருந்து, வலி அல்லது அவசரம் பற்றியது |
| `care_teach_required_error` | Please fill in the required fields. | கட்டாயப் புலங்களை நிரப்பவும். |
| `care_teach_continue` | Continue to recording | பதிவுக்குத் தொடரவும் |
| `care_teach_say_count` | Say it your way, %1$d times | உங்கள் பாணியில் %1$d முறை சொல்லுங்கள் |
| `care_teach_reassure` | No need to say it clearly. Puriyum learns the way you say it. | தெளிவாகச் சொல்லத் தேவையில்லை. நீங்கள் சொல்லும் விதத்தைப் புரியும் கற்றுக்கொள்ளும். |
| `care_teach_take_label` | Take %1$d | பதிவு %1$d |
| `care_teach_take_saved` | Saved | சேமிக்கப்பட்டது |
| `care_teach_listening` | Listening… | கேட்கிறது… |
| `care_teach_mic_start_cd` | Start recording | பதிவு தொடங்கு |
| `care_teach_mic_stop_cd` | Stop recording | பதிவு நிறுத்து |
| `care_teach_record_again` | Record again | மீண்டும் பதிவு செய் |
| `care_teach_update_model` | Update voice model | குரல் மாதிரியைப் புதுப்பி |
| `care_teach_training_title` | Updating voice model… | குரல் மாதிரி புதுப்பிக்கப்படுகிறது… |
| `care_teach_training_progress` | %1$d%% complete | %1$d%% முடிந்தது |
| `care_teach_training_done` | Voice model updated. | குரல் மாதிரி புதுப்பிக்கப்பட்டது. |
| `care_teach_training_failed` | Could not update the model. Your previous model is still active. | மாதிரியைப் புதுப்பிக்க முடியவில்லை. முந்தைய மாதிரி செயல்பாட்டில் உள்ளது. |
| `care_teach_training_not_enough` | Record at least 2 phrases with 2 takes each to build the model. | மாதிரி உருவாக்க குறைந்தது 2 சொற்றொடர்களைத் தலா 2 முறை பதிவு செய்யுங்கள். |
| `care_teach_perm_title` | Microphone access needed | மைக்ரோஃபோன் அனுமதி தேவை |
| `care_teach_perm_body` | Puriyum needs the microphone to record takes. Everything stays on this phone. | பதிவு செய்ய மைக்ரோஃபோன் தேவை. அனைத்தும் இந்த போனிலேயே இருக்கும். |
| `care_teach_allow_mic` | Allow microphone | மைக்ரோஃபோனை அனுமதி |
| `care_teach_open_settings` | Open settings | அமைப்புகளைத் திற |
| `care_teach_low_storage` | Less than 50 MB free. Free up space before recording. | 50 MB க்கும் குறைவான இடம் உள்ளது. பதிவு செய்ய இடத்தைக் காலியாக்குங்கள். |
| `care_teach_cap_reached` | This phrase already has the maximum number of saved takes. | இந்த சொற்றொடருக்கு அதிகபட்ச பதிவுகள் உள்ளன. |
| `care_teach_mic_unavailable` | Could not open the microphone. Try again. | மைக்ரோஃபோனைத் திறக்க முடியவில்லை. மீண்டும் முயற்சிக்கவும். |
| `care_teach_mic_interrupted` | Recording was interrupted. Try again. | பதிவு தடைபட்டது. மீண்டும் முயற்சிக்கவும். |
| `care_teach_save_failed` | Could not save the take. Try again. | பதிவைச் சேமிக்க முடியவில்லை. மீண்டும் முயற்சிக்கவும். |
| `care_take_too_short` | I didn't hear anything. Hold the phone closer. | ஒன்றும் கேட்கவில்லை. போனை அருகில் பிடித்துச் சொல்லுங்கள். |
| `care_take_too_long` | A bit long. Try keeping it under 6 seconds. | மிக நீளமாக உள்ளது. 6 வினாடிகளுக்குள் சொல்லவும். |
| `care_take_too_quiet` | A bit quiet. Try once more, closer to the phone. | குரல் மெதுவாக உள்ளது. போனுக்கு அருகில் மீண்டும் சொல்லவும். |
| `care_take_clipped` | A bit too loud. Hold the phone slightly further back. | மிக சத்தமாக உள்ளது. போனைச் சற்றுத் தள்ளிப் பிடிக்கவும். |
| `care_teach_phrase_missing` | Could not find that phrase. | அந்த சொற்றொடர் கிடைக்கவில்லை. |
| `care_history_title` | Said today | இன்று பேசியது |
| `care_history_title_en_sub` | What Puriyum said for you | What Puriyum said for you |
| `care_history_keep` | Kept only on this phone. Auto-delete after 30 days. | இந்த போனில் மட்டுமே இருக்கும். 30 நாட்களில் தானாக நீங்கும். |
| `care_history_auto_delete_cd` | Auto-delete after 30 days | 30 நாட்களில் தானாக நீக்கு |
| `care_history_empty` | Nothing recorded in history yet. | வரலாறு இன்னும் காலியாக உள்ளது. |
| `care_history_today` | Today | இன்று |
| `care_history_yesterday` | Yesterday | நேற்று |
| `care_history_not_clear` | Not clear, asked to repeat | புரியவில்லை, மீண்டும் கேட்டது |
| `care_history_say_again` | Say it again | மீண்டும் சொல்லு |
| `care_history_speaking` | Saying: %1$s | சொல்கிறது: %1$s |
| `care_history_speak_error` | Could not play audio. Check volume and voice settings. | ஒலியை இயக்க முடியவில்லை. ஒலி அளவு மற்றும் குரல் அமைப்புகளைச் சரிபார்க்கவும். |
| `care_privacy_title` | Privacy | தனியுரிமை |
| `care_privacy_title_en_sub` | Offline and privacy | Offline and privacy |
| `care_privacy_hero` | Everything Puriyum does stays on this phone | புரியும் செய்யும் அனைத்தும் இந்த போனிலேயே இருக்கும் |
| `care_privacy_no_internet_title` | No internet needed | இணையம் தேவையில்லை |
| `care_privacy_no_internet_body` | The app has no internet permission at all. | இந்த செயலிக்கு இணைய அனுமதியே இல்லை. |
| `care_privacy_see_proof` | See proof | சான்றைப் பார் |
| `care_privacy_hide_proof` | Hide proof | சான்றை மறை |
| `care_privacy_proof_none` | No permissions reported by Android. | Android அனுமதிகள் எதுவும் தெரிவிக்கவில்லை. |
| `care_privacy_row_recordings` | Voice recordings | குரல் பதிவுகள் |
| `care_privacy_recordings_value` | %1$d, on this phone | %1$d, இந்த போனில் |
| `care_privacy_row_model` | Personal voice model | தனிப்பட்ட குரல் மாதிரி |
| `care_privacy_model_value` | Version %1$d · %2$s | பதிப்பு %1$d · %2$s |
| `care_privacy_model_none` | Not trained yet | இன்னும் பயிற்சி செய்யப்படவில்லை |
| `care_privacy_location_ai_chip` | On the AI chip | AI சிப்பில் |
| `care_privacy_location_this_phone` | On this phone | இந்த போனில் |
| `care_privacy_row_captions` | Live captions | நேரடி உரை |
| `care_privacy_row_tts` | Tamil voice output | தமிழ் குரல் வெளியீடு |
| `care_privacy_status_on_device` | On device | இந்த போனில் |
| `care_privacy_status_checking` | Checking… | சரிபார்க்கிறது… |
| `care_privacy_status_install_pack` | Install speech pack | பேச்சுப் பொதியை நிறுவு |
| `care_privacy_status_install_tamil` | Install Tamil voice | தமிழ் குரலை நிறுவு |
| `care_privacy_status_unavailable` | Not available | கிடைக்கவில்லை |
| `care_privacy_move_title` | Move model to another phone | மாதிரியை வேறு போனுக்கு நகர்த்தவும் |
| `care_privacy_move_body` | Export or import an encrypted .puriyum file offline with a 6-digit code. | 6 இலக்கக் குறியீட்டுடன் மறைகுறியாக்கப்பட்ட .puriyum கோப்பை ஆஃப்லைனில் ஏற்றுமதி அல்லது இறக்குமதி செய்யவும். |
| `care_privacy_import_action` | Import a voice model | குரல் மாதிரியை இறக்குமதி செய் |
| `care_privacy_export_action` | Export from Caregiver | பராமரிப்பாளரிலிருந்து ஏற்றுமதி செய் |
| `care_privacy_on_device_ai_title` | On-device AI | சாதனத்தில் உள்ள AI |
| `care_privacy_on_device_ai_sub` | Hardware, execution provider and latencies | வன்பொருள், இயக்கி மற்றும் நேர அளவுகள் |
| `care_privacy_caregiver_title` | Therapist and family | தெரபிஸ்ட் மற்றும் குடும்பம் |
| `care_privacy_caregiver_sub` | PIN-locked stats, teaching and settings | PIN பூட்டப்பட்ட புள்ளிவிவரங்கள், கற்பித்தல் மற்றும் அமைப்புகள் |
| `care_privacy_delete_all` | Delete everything | அனைத்தையும் நீக்கு |
| `care_privacy_delete_dialog_title` | Delete everything? | அனைத்தையும் நீக்கவா? |
| `care_privacy_delete_confirm` | Delete all %1$d recordings and the voice model? This can't be undone. | %1$d பதிவுகளையும் குரல் மாதிரியையும் நீக்கவா? இதைத் திரும்பப் பெற முடியாது. |
| `care_privacy_delete_failed` | Could not delete everything. Please try again. | அனைத்தையும் நீக்க முடியவில்லை. மீண்டும் முயற்சிக்கவும். |
| `care_import_title` | Import a voice model | குரல் மாதிரியை இறக்குமதி செய் |
| `care_import_title_en_sub` | Import a voice model | Import a voice model |
| `care_import_sub` | Choose a .puriyum file from the other phone and enter its 6-digit pairing code. | மற்ற போனில் இருந்து .puriyum கோப்பைத் தேர்ந்தெடுத்து 6 இலக்க இணைப்புக் குறியீட்டை உள்ளிடவும். |
| `care_import_pick_file` | Choose .puriyum file | .puriyum கோப்பைத் தேர்ந்தெடு |
| `care_import_file_selected` | File selected: %1$s | தேர்ந்தெடுத்த கோப்பு: %1$s |
| `care_import_no_file` | No file selected yet. | இன்னும் கோப்பு தேர்ந்தெடுக்கப்படவில்லை. |
| `care_import_code_label` | 6-digit pairing code | 6 இலக்க இணைப்புக் குறியீடு |
| `care_import_button` | Import model | மாதிரியை இறக்குமதி செய் |
| `care_import_working` | Decrypting and saving… | மறைகுறியாக்கம் நீக்கி சேமிக்கிறது… |
| `care_import_retraining` | Retraining for this phone… | இந்த போனுக்கு மீண்டும் பயிற்சி அளிக்கிறது… |
| `care_import_error_no_file` | Please choose a .puriyum file first. | முதலில் .puriyum கோப்பைத் தேர்ந்தெடுக்கவும். |
| `care_import_error_invalid_code` | Pairing code must be exactly 6 digits. | இணைப்புக் குறியீடு 6 இலக்கங்களாக இருக்க வேண்டும். |
| `care_import_error_bad_magic` | This is not a valid Puriyum export file. | இது சரியான புரியும் ஏற்றுமதி கோப்பு அல்ல. |
| `care_import_error_version` | This export file version is not supported. | இந்த ஏற்றுமதி கோப்புப் பதிப்பு ஆதரிக்கப்படவில்லை. |
| `care_import_error_decrypt` | Wrong pairing code or damaged file. | தவறான இணைப்புக் குறியீடு அல்லது சேதமடைந்த கோப்பு. |
| `care_import_error_unsafe` | This export file failed safety checks. | இந்த ஏற்றுமதி கோப்பு பாதுகாப்பு சோதனையில் தோல்வியடைந்தது. |
| `care_import_error_corrupt` | This export file is incomplete or corrupted. | இந்த ஏற்றுமதி கோப்பு முழுமையடையவில்லை அல்லது சேதமடைந்துள்ளது. |
| `care_import_error_size` | This export file exceeds the 200 MB limit. | இந்த ஏற்றுமதி கோப்பு 200 MB வரம்பை மீறுகிறது. |
| `care_import_error_io` | Could not read the selected file. | தேர்ந்தெடுத்த கோப்பைப் படிக்க முடியவில்லை. |
| `care_ai_title` | On-device AI | சாதனத்தில் உள்ள AI |
| `care_ai_title_en_sub` | Technical diagnostics | Technical diagnostics |
| `care_ai_sub` | Read-only panel showing what runs on this phone. | இந்த போனில் இயங்கும் தகவல்களைப் பார்க்கும் படிக்க மட்டும் திரை. |
| `care_ai_label_device` | Device | சாதனம் |
| `care_ai_label_soc` | SoC / Hardware | SoC / வன்பொருள் |
| `care_ai_label_encoder` | Active encoder | செயலில் உள்ள என்கோடர் |
| `care_ai_label_provider` | Execution provider | இயக்க வழங்குநர் |
| `care_ai_label_honest_location` | Where learning runs | கற்றல் நடக்கும் இடம் |
| `care_ai_label_model_version` | Model version | மாதிரி பதிப்பு |
| `care_ai_label_phrases` | Phrases in model | மாதிரியில் உள்ள சொற்றொடர்கள் |
| `care_ai_label_last_train` | Last training duration | கடைசி பயிற்சி நேரம் |
| `care_ai_label_last_encode` | Last encode duration | கடைசி என்கோடிங் நேரம் |
| `care_ai_label_captions` | Live captions engine | நேரடி உரை இயந்திரம் |
| `care_ai_label_tts` | Tamil TTS status | தமிழ் TTS நிலை |
| `care_ai_not_measured` | Not yet measured | இன்னும் அளவிடப்படவில்லை |
| `care_ai_duration_ms` | %1$d ms | %1$d ms |
| `care_ai_latency_heading` | Recent recognition latencies (last 20) | சமீபத்திய அடையாள நேர அளவுகள் (கடைசி 20) |
| `care_ai_stage_preprocess` | Preprocess | முன் செயலாக்கம் |
| `care_ai_stage_encode` | Encode | என்கோட் |
| `care_ai_stage_match` | Match | பொருத்தம் |
| `care_ai_stage_total` | Total | மொத்தம் |
| `care_ai_latency_row` | Mean %1$s ms · p50 %2$s ms · p95 %3$s ms (n=%4$d) | சராசரி %1$s ms · p50 %2$s ms · p95 %3$s ms (n=%4$d) |
| `care_ai_encoder_size_hint` | Whisper tiny (int8 / fp32) or MFCC fallback | Whisper tiny (int8 / fp32) அல்லது MFCC மாற்று |
| `care_ai_provider_qnn` | QNN HTP (Hexagon NPU) | QNN HTP (Hexagon NPU) |
| `care_ai_provider_nnapi` | NNAPI | NNAPI |
| `care_ai_provider_xnnpack` | XNNPACK (CPU) | XNNPACK (CPU) |
| `care_ai_provider_cpu` | CPU | CPU |
| `care_ai_provider_none` | MFCC only (no neural encoder) | MFCC மட்டும் (நரம்பியல் என்கோடர் இல்லை) |

Total feature string keys listed: 458.
