# Streamlit frontend

Uses the same MySQL database (`hotel_db`) as the Java console app.

```bash
# once, from the project folder
mysql -u root -p < schema.sql

cd streamlit_app
pip install -r requirements.txt
streamlit run app.py
```

Database login: set `DB_USER` / `DB_PASSWORD` (and optionally `DB_URL`) if yours differ
from the defaults in `HotelDAO.java`.

In the Codespace (MySQL root has no password): `DB_PASSWORD= streamlit run app.py`

Staff accounts are the same as in `Admin.java`.

The Java app reads the database only at startup, so don't run both at once.
