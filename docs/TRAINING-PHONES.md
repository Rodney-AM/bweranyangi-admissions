# Training with messages on the participants' phones

`start-training.bat` runs the practice copy for staff training. Every SMS and email the system sends to a
participant shows on their own phone within seconds, and nothing reaches the sample applicants (their made-up
numbers may belong to real people).

## On the day

1. Connect this computer and the participants' phones to the **same Wi-Fi** (a phone hotspot works too).
2. Double-click `start-training.bat`. Chrome opens the trainer's screen, `/training/people`, with a QR code. Show
   it on the projector. If Windows asks whether Java may use the network, choose **Private networks** and **Allow**.
3. Each participant scans the QR code (or types the address shown, e.g. `http://192.168.1.23:8081/training`) and
   types their **name, phone number and email**. Their phone now shows "My messages".
4. When they fill in a practice application (Day 2), they use **their own phone number and email as the parent's**.
   From then on every message about that application arrives on their phone: the reference number, admission and
   commitment fee, reminders, place confirmed, reporting day reminder, a corrected number with the SMS sent again.
5. The trainer's screen lists who joined; **Remove** takes someone off. "Remove everyone" clears the list after
   the training.

The sample applications' messages still show on the demo phone, `/demo/messages`.

## Real SMS and emails (when the keys are ready)

Without keys, messages show on the participants' phone pages only. That is enough for the whole training.

To have participants also receive **real** SMS and emails, create this file on the training computer, **outside
the project folder**, so the keys never go into the code or GitHub:

`C:\Users\<you>\.bweranyangi\training-keys.bat`

```bat
rem Africa's Talking (live account, not "sandbox": sandbox messages never reach phones)
set AT_USERNAME=the-account-username
set AT_API_KEY=the-api-key
rem set AT_SENDER_ID=BWERANYANGI   (only once the sender name is registered)

rem The school's Gmail, with an app password (Google account > Security > App passwords)
set SMTP_HOST=smtp.gmail.com
set SMTP_PORT=587
set SMTP_USER=bweranyangisss@gmail.com
set SMTP_PASSWORD=the-16-letter-app-password
set MAIL_FROM=bweranyangisss@gmail.com
```

Then start `start-training.bat` again. The trainer's screen shows "Real SMS: on (participants only)". Real
messages go **only** to the phones and emails on the training list; everything else stays on the demo phone.
Each real SMS costs the Africa's Talking rate (about UGX 30). Delivery reports ("delivered" / "not delivered")
need a public address, so on this computer messages show as sent; the cloud copy shows delivery too.

## Notes

- The list is kept in `data\training-people.json`, so restarting keeps it.
- The live site never shows these pages and ignores the list: there, every parent gets their messages.
