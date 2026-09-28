# Reference Product — Screen-by-Screen Report

**Source:** OurSchoolSoftware "School Management System DEMO" (YouTube `-CLz6F1dKts`, 23:34). The frames were viewed at 1080p.
**Purpose:** feature analysis only. This report describes what each screen does, so we can design our own product. It isn't meant for copying their layout, colours or branding.
**Timestamps** (mm:ss) link to the video, so you can check any item yourself.

---

## 0. Global layout (seen on every admin page)

- **Left sidebar:** dark blue and collapsible, with the school logo and "Demo Admin" at the top. Menu groups expand into sub-items (full list in section 13).
- **Top bar:**
  - A global **Student Search** box by name or roll ID.
  - A **Language** selector (English).
  - A **Campus** selector (Main Campus).
  - 5 icon buttons with count badges: quick-add, requests, messages, notifications and leave.
  - The user name and **Log Out**.
- **Shortcut strip:** on dashboards, a row of about 20 coloured icon buttons that jump straight to common pages.
- **Footer:**
  - A **"Running Session: 2022–2023" selector**, so the whole app works inside one academic year.
  - Links to the website, the profile and logout.
- **Standard list page:**
  - A rows-per-page dropdown (20).
  - **Excel / CSV / PDF / Print** buttons.
  - A search box and pagination.
  - Coloured action buttons on each row.
- **Standard filter page:** Campus → Class → Section (→ Type/Date) dropdowns plus a green **Filter Data** button. An empty-state illustration shows "No Data Filtered" until you filter.
- **Modals:** payments and salaries use a centred popup form with a Save button.

---

## 1. Dashboards

### Admin dashboard (02:06–03:00, 14:10)
- **8 KPI cards:**
  - Dues (count + amount)
  - Total Income This Year
  - Income This Month
  - Income Today
  - Profit This Month
  - Total Expense This Year
  - Expense This Month
  - Expense Today
- **"Month Wise Paid/Unpaid Fee Report for Current Year":** a green/red bar chart for each month.
- **Side cards:**
  - Total Students (boys/girls split)
  - Parents (total registered)
  - Staff (male/female)
  - Present Students Today (attendance %)
- **Class-wise table:** Class | Section Strength | Present Today | Absent Today | On Leave | Expected fee | Generated | Paid Amount | Balance, with a total row.
- **Month-wise income line chart** and a **Staff Attendance donut** ("Staff Present Today").
- The dashboard figures update live after each payment or expense (13:21).

### Teacher dashboard (00:53)
- **Cards:** Total Students, Boys, Girls, Class Attendance %.
- **Latest Admissions:** a grid of avatars with names and dates.
- **Present vs Absent** donut chart.
- **Sidebar:** Dashboard, Student List, Manage Attendance, Marks Entry, Study Materials – Lectures, Daily Diary, Online Classes, Attendance Report, School Noticeboard.
- **Extra links:** Change Password, Video Tutorials, Support Chat.

### Accountant dashboard (06:32)
- **Cards:** Income Today, Expense Today, Income This Month, Expense This Month. Each card shows who it belongs to ("By: Demo Accountant"), so every figure is per accountant.
- **Charts:** a month-wise income chart and an Income vs Expenses chart.
- **Sidebar:** only fee and expense items (listed in section 13).

---

## 2. Global student search result (01:28)
- **Columns:** Roll ID | Photo | Name | Parent Name | Class | Section | Campus | Parent Phone.
- **Buttons on each row:**
  - **Generate ID** (ID card)
  - **Dues & Payments**
  - **View Profile**
  - **Action** dropdown (edit, delete, deactivate)

---

## 3. Admissions

### Admit Student form (03:18)
- **Student Information:** Name, Gender, Date of Birth, Photo upload.
- **Parent Information:**
  - Father Name
  - Father ID Card (national ID number, which is used later to link siblings)
  - Father Email, Father Phone, Mother Phone
  - Religion, Home Address
- **Other Information:** Monthly Fee, Discounted Student? (Yes/No), Transport Route, …
- **Academic Information:** Student Code (auto-generated), Campus, Class, Section.
- **Key design point:** the student's monthly fee is stored on the admission form, and monthly fee generation reads it from there.

### Admit Bulk Student (03:26)
- **Form:** Class + Section, a file upload, and **Create Parent Accounts? (Yes/No)**.
- **Buttons:** **Import Student Data** and **Download Sample File** (a CSV template).
- **Step-by-step instructions** on the page: download the sample → fill it in → upload one file per class/section.

### Other admission sub-pages (03:26–03:52)
- **Admission Requests:** comes with a badge count. Requests submitted from the website or app are approved here.
- **Admission Inquiries:**
  - **Manage Inquiries:** saved walk-in enquiries, each convertible into an admission in one click.
  - **Send SMS To Inquiries.**
- **Print Admission Forms:** filter by Campus / Class / Section / Range (All Students), then print the forms in bulk.

---

## 4. Student management

### Student Information (03:57)
- **Filters:** Campus, Class, Section, Type (Active Students / inactive).
- **Columns:** Roll ID | Photo | Name | Parent Name | Class | Section | Campus | Parent Phone.
- **Buttons on each row:**
  - **Generate ID**
  - **Reset Password** (the student's login)
  - **View Profile**
  - **Action** (edit / delete / deactivate)

### Student Promotion (04:26)
- **Fields:** Campus, **Promotion From** Class + Section, and **Promotion To** Class + Section.
- **Button:** **Manage Promotion** lists the students to promote.

### Student Birthdays (04:35)
- **Columns:** Roll | Picture | Student | Parent | Class | Section | Birthday | Status ("Today is their Birthday").
- **Buttons:** **Wish** (sends SMS to the parent) and **Print Birthday Card**.

### Student Transfer (04:44)
- Moves students from one campus to another.

---

## 5. Parent accounts and the parent mobile app (04:53–05:37)
- **Manage Parent Accounts:**
  - **Columns:** Parent ID | Name | Email | Phone | **ID Card Number** | Profile | Options.
  - An **Add New Parent** button.
- **Account Requests:** a sub-page with a badge count.
- **Sibling linking:** children are linked to a parent through the **father's national ID number**.
- **Parent mobile app** (branded "educationist"):
  - Header: parent name + "Parent Account", then a **Due Amount** card and **Connected Students**.
  - Main menu grid: **Attendance, Payments, Timetable, Marks, Online Classes, Homework Diary, Notice Board, Leave Application**, and more.

---

## 6. ID cards (05:47–06:23)
- **Student / Staff card printing:** filter by class, then **Print All**. The system generates cards for the whole class at once.
- **Front of the card:** school logo + name, student photo, name, **barcode of the roll ID**.
- **Back of the card:** Campus, Class, Student ID, Father Name, Emergency Contact, plus the school address, phone and email.
- **Layout:** 4 cards per landscape A4 page (front + back side by side).
- **ID Card Settings:** upload the background artwork, separately for student and staff cards.
- **Main purpose:** the barcode is later used for **scan-to-mark attendance**.

---

## 7. Attendance

### Manual student attendance (07:18)
- **Fields:** Type (Manual / Digital), Class, Section, Date → **Manage Attendance**.
- **Automatic SMS:** saving the attendance automatically texts the parent of each absent child. Example wording (07:47): *"Dear Parent, your child {name} is absent from School today. Please ensure regular attendance of your child to avoid loss of studies."*

### Digital (barcode) attendance (08:14–08:30)
- **Page:** a campus + date header, a **camera selector** (webcam), a "Flash Light" toggle and a live camera preview.
- **How it works:** hold an ID card barcode up to the camera to mark the student present. It also works with a USB barcode scanner.
- **Button:** **Close & Save Attendance**.

### Staff attendance (08:39)
- **Filters:** Campus, **Staff Category**, **Type (Biometric / Manual)**, Date.
- **Bulk buttons:** **Mark All Present / Mark All Absent / Mark All Holiday / Mark All Sunday**.
- **Row columns:** # | ID | Name | Father/Husband | Designation | **Attendance Status** dropdown | **Late Arrival** (Yes/No).
- **Option:** **Notify Late & Absent Teachers** (Yes/No), then **Save Changes**.
- **Biometric devices:** the entry time is recorded (it appears later in the staff attendance report).

---

## 8. Online classes and timetable (08:49–09:07)
- **Online Class Management:**
  - **Columns:** # | Class Topic | Start Time | Password | Class | Section | Date | Timing | Created By | **Join Class** | Delete.
  - Some rows show **Approve Class**, because classes created by teachers need admin approval.
  - An **Add New Class** button.
- **Timetable Management:** a timetable for each class, which can be printed.

---

## 9. Fees and accounting (the most detailed module)

### Generate Monthly Fee (09:26)
- **Fields:** Campus, Class, Section, **Fee Month**, **Fee Year**, **Due Date**, **Late Fee** → **Generate Fee**.
- **Amount:** comes from each student's admission form.
- **Duplicate protection:** it warns you when a fee for that month has already been generated.

### Other ways to generate fees (10:22–10:30)
- **Generate Custom Fee:** any title and any amount.
- **Generate Transport Fee.**
- **Fee Types:** a list of fee heads.

### Family Credit System (09:54)
- **Columns:** Parent ID | Name | Email | Phone | ID Card Number | **Available Credit** | **Update Credit (+)** | **Connected Students**.
- **How it works:** a parent pays in advance. When fees are generated later, the amount is automatically taken from the credit and those fees are marked paid.

### Family Fee Calculator (10:39)
- **Input:** search unpaid invoices by the **father's ID card number**, typed in or scanned from the card's barcode.
- **Result:** all unpaid invoices of all siblings are combined, then you can pay directly or print the combined invoice.

### Other accounting sub-pages (sidebar, 11:08)
- **Direct Payment:** a payment without an invoice.
- **SMS To Fee Defaulters:** a whole class at once.
- **Balance Sheet** and **Deleted Fees** (an audit of deleted invoices).
- **Generate Fee Increment → by Percentage / by Amount**, and **Generate Fee Decrement**, applied in bulk at year end.
- **Discounted Students** and **Print Fee Vouchers**.

### Printed fee voucher (11:27–12:00), 3 copies per student: Parent / School / Bank
- **Header:** school logo + name, copy label.
- **Student block:** Roll | Class | Name | Campus | **Voucher # (e.g. DEC-004-12)**.
- **Barcode:** "Scan Bar Code For Quick Payment".
- **Bank block:** Bank name, Branch, Account Title, Account number.
- **Fee table:**
  - Monthly Fee of {Month}
  - **Arrears: a list of the unpaid months** with their total
  - Subtotal, Late Fee (Arrears)
- **Totals:** Total, **After Due Date** amount, **Due Date**, **Valid Till**.
- **Footer:** "Computer generated, no manual corrections", Authorized Signature, Bank/School Stamp.
- **Print option:** a "1 copy" mode puts 3 students on one page to save paper.

### Fee Payment (Student Fee Management) (12:15–13:14)
- **Tabs:** **Search Student**, and **Cross-Campus Payment or Payment by CNIC** (the father's ID).
- **Invoice columns:** Roll | Student | Parent | Fee Title | Total | Disc. | Late Fee | Paid | Due | **Status (Paid / Unpaid)** | **Print Receipt** or **Take Payment** | Options.
- **Payments History:** a table below the invoices.
- **Take Payment popup:**
  - Late Fee, Total Due, **Payment** (partial allowed), **Discount**
  - **Method** (Cash, …), Date
  - **SMS Notification (Yes/No)**, then Save
- **After saving:**
  - A payment-received SMS goes to the parent with the student name, amount, date/time, fee title and the name of the person who received it.
  - The dashboard cards update.

### Daily balance sheet (17:16–17:42)
- **Tabs:** Current Day, Yesterday … Six Days Ago.
- **Header:** For Date | Campus | **Accountant** | Print Date.
- **Tables:** payments on the left (St. Roll | Name | Class | Payment Title | Amount) and expenses on the right.
- **Totals:** Total Payment Today, Total Expenses Today, **Cash in Hand**.
- **Signature lines:** Checked By / Received By / Stamp. The accountant hands this sheet and the cash to the owner every day.

---

## 10. Expenses, salaries and loans

### Expense Management (13:54)
- Record expenses. The dashboard's "expense today/month/year" and the reports update automatically.

### Staff Salary Management (14:27–15:05)
- **Generate Salary:** pick a month. One click creates salary rows for all staff ("Salary Generated Successfully").
- **Columns:**
  - Slip ID | Photo | Name | Salary Month
  - **Present | Absent | Late | Basic | Salary Generated** (calculated from attendance)
  - **Amount Paid | Loan Repayment**
  - Actions (**Issue Amount** / **Print Slip**), Status (Pending / Issued), Delete
- **Issue Amount popup:**
  - **Bonus**, **Deduction Title + Deduction Amount**
  - Payment, Method, **Fully Paid?**
  - **Notify Employee** (Yes/No), then Save
- **Salary Generation Settings:** a separate page.

### Teacher Loan Management (15:14)
- **Loan Applications columns:** ID | Photo | Teacher | Requested Amount | Approved Amount | **Installments** | Repaid Amount | **Remaining Amount** | Status | Action.
- **Button:** **Add New Application**.
- **Automatic deduction:** each month's salary generation deducts one instalment automatically until the loan is cleared.

---

## 11. Reports (15:53–17:07)
- **Reporting Area menu:**
  - Fee Defaulter, Income, Expense
  - List of Paid Invoices, Discount Report
  - **Accounts Summary**, Detailed Income, Salary
  - Admission Date, Student Information
  - Attendance (student and staff)
  - Balance Sheet per account
- **Accounts Summary Report:** filters are Campus | Type (**Day by Day** / month-wise) | Month | Year. It shows income, expense and profit/loss per day or per month.
- **Student Attendance Sheet:**
  - Printable, with a school header, campus, class, section and month.
  - Grid: Roll | Student | Parent | days 1–31, with codes **P / A / L / H / S** (present, absent, leave, holiday, Sunday).
  - **Present Days / Absent Days** totals and a **Print Attendance Sheet** button.
- **Staff attendance report:** also shows the **entry time** from the biometric device.

---

## 12. Exams and results (18:19–19:41)

**Exam Management sub-menu:** Exam Term/Semester List, **Assign Exam Grades** (grade bands), Marks Entry, **Teacher Remarks**, **Exam Timetable**, **Tabulation Sheet**, **Position Holders**, **Print Admit Cards/Slips**, **Send Marks by SMS** (term-wise / final result), **Print Marksheets**.

### Term marksheet (18:55)
- **Header:** Student / Roll | Parent / Campus | Class / Section | Campus / Session, plus the photo.
- **Subject table:** Subject | Obtained | Total | Minimum Marks | Percentage | **Pass/Fail** | **Highest in Class** | Teacher Remarks (Good / Very Good / Need Improvement) | Attendance.
- **Summary row:** Total Obtained | Total Marks | Passing Marks | Percentage | **Position in Class** | **Grade** | Status | **Final Result (PASS/FAIL)**.
- **Progress Overview:** a bar chart of obtained vs total marks for each subject.
- **Footer:** stamp/signature and print date.

### Final (combined) result card (19:13)
- **Header:** "Result Card For Session 2022–2023".
- **Columns per subject:** marks for each exam (1st, 2nd, …), then Obtained | Total | Minimum | Percentage | Remarks.
- **Summary:** total, passing marks, percentage, position, grade, status, final result, and a progress chart.

### Certificates (19:51)
- **Certificate Printing** and **Certificate Templates** (editable).
- **Example:** a School Leaving Certificate with a decorative border, logo, GR number, roll number and a body text filled in automatically (name, father, class passed, date). It has Authorized Signature, Issuance Date and School Stamp.
- **India:** the Transfer Certificate (TC) would be a template here.

---

## 13. Learning, communication, admin

- **Daily Homework Diary (20:02):**
  - Pick Campus, Class, Section and Date, then **one text box per subject** (English, Urdu, Science…).
  - The diary shows up in the parent and student apps. A "Send" button texts it to the whole class.
- **Study Materials – LMS (20:33):**
  - **Columns:** Code | Title | Description | Subject | Uploader | Date | **File Type (video / picture / document)** | File/URL (YouTube links allowed) | view / download | Delete.
- **Leave Management (20:49):**
  - **Columns:** Request ID | Student | Requested By (parent) | Reason | From | To | **Status (Approved / Rejected)** | Action.
- **SMS Management (20:58–21:35):**
  - Send to parents, staff or specific numbers, with an **SMS History** (message, to, status, date/time, **Resend**) and a **Check SMS Balance** button.
  - **SMS Templates:** one per event (Inquiry Add, Inquiry Admit, Exam Marks, Final Exam Marks, Absent, Fee Paid…). Each has **supported tags** such as `$student_name $parent_name $roll_number $class_name $section_name $campus_name $school_name $exam_name $session`.
- **Mobile App Notifications (21:35):** push notifications to Parents, Staff or Students.
- **Email Alerts** and **School Noticeboard** (image or notice shown in the app).
- **Manage Campuses:** add and manage multiple campuses.
- **Admin Roles Management (22:08):**
  - **Columns:** Admin ID | Photo | Name | Email | Phone | **Admin Of (campus)** | **Type (Super Admin / campus admin)** | Reset Password | Action.
  - An **Add New Admin** button.
- **Other:** Transport, **Manage Biometric Devices**, **Website Management** (edits the school's public website) and Settings.
- **Stock & Inventory (18:00):** **Point of Sale**, Manage Categories, Products & Stock and **Add Bulk Products**, with barcodes for books, uniforms and so on.

### Full admin menu (for reference)
Dashboard · Admission Management · Student Management · Parent Accounts · Staff Management · ID Card Printing · Accountants · Public Messages · Classes · Subjects · Manage Attendance · Online Classes · Timetable Management · Fee Payment · Accounting · Expense Management · Staff Salary Management · Reporting Area · Stock & Inventory · Exam Management · Certification · Daily Homework Diary · Study Materials – LMS · Leave Management · SMS Management · Mobile App Notifications · Email Alerts · School Noticeboard · Manage Campuses · Admin Roles Management · Transport · Manage Biometric Devices · Website Management

**Accountant menu:** Dashboard · Fee Payment · Family Fee Calculator · Generate Monthly / Custom / Transport Fee · Fee Types · Family Credit System · Direct Payment · SMS To Fee Defaulters · Balance Sheet · Deleted Fees · Print Fee Vouchers · Expense Management

---

## 14. Design ideas worth taking (in our own implementation)
1. **Academic session selector** in the footer or header, scoping all data to one year.
2. **One list-page component** (paging, export to Excel/CSV/PDF/Print, search), reused on every screen.
3. **One filter-bar pattern:** Campus → Class → Section → Filter.
4. **The student's monthly fee lives on the student record**, so fee generation is one click per class.
5. **The father's ID number is the family key.** It's used for sibling linking, the family fee calculator, family credit and cross-campus payment. (For India, use a phone number or a guardian ID instead of CNIC.)
6. **Barcode on ID cards and vouchers**, which drives attendance and quick fee lookup.
7. **Event-based SMS templates with tags**, plus per-action "notify? yes/no" switches.
8. **Per-accountant figures and a daily cash-in-hand sheet** for cash control.
9. **Attendance drives salaries, and salary generation deducts loan instalments** automatically.
10. **Audit-style pages,** such as "Deleted Fees", so nothing silently disappears.

## 15. Changes for India
Use INR (₹) with Indian number grouping (1,00,000), the Asia/Kolkata time zone, and UPI/Razorpay instead of bank vouchers only. Offer a Transfer Certificate template, use guardian mobile or Aadhaar-free IDs instead of CNIC, add languages (English / Hindi / Kannada), and support CBSE/State grade bands.
