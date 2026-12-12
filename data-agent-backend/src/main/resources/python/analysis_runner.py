import json
import os
import runpy
import tempfile
from decimal import Decimal

tempfile.tempdir = os.getcwd()

with open('input.json', encoding='utf-8') as source:
    snapshot = json.load(source, parse_float=Decimal)
with open('options.json', encoding='utf-8') as source:
    options = json.load(source)
values = runpy.run_path('analysis.py', run_name='__main__', init_globals={
    'data': snapshot['rows'], 'columns': snapshot['columns']})
result = values.get('result')
if not isinstance(result, list) or any(not isinstance(row, dict) for row in result):
    raise ValueError('Assign result to a list of dict rows')
if len(result) > options['max_rows']:
    raise ValueError('Result exceeds the configured row limit')
columns = list(result[0]) if result else []
keys = set(columns)
for row in result:
    if set(row) != keys or any(not isinstance(key, str) for key in row):
        raise ValueError('Result rows must have identical string keys')
    if any(value is not None and not isinstance(value, (str, int, float, bool, Decimal))
           for value in row.values()):
        raise ValueError('Result values must be JSON scalars')
    if any(isinstance(value, Decimal) and not value.is_finite() for value in row.values()):
        raise ValueError('Result decimals must be finite')
encoder = json.JSONEncoder(ensure_ascii=False, allow_nan=False)
with open('result.json', 'w', encoding='utf-8') as target:
    size = 2
    target.write('[')
    for index, row in enumerate(result):
        # The validated shape is flat; only Decimal needs exact numeric-token handling.
        fields = (encoder.encode(key) + ':' +
                  (str(value) if isinstance(value, Decimal) else encoder.encode(value))
                  for key, value in row.items())
        chunk = (',' if index else '') + '{' + ','.join(fields) + '}'
        size += len(chunk.encode('utf-8'))
        if size > options['max_bytes']:
            raise ValueError('Result exceeds the configured byte limit')
        target.write(chunk)
    target.write(']')

output_format = options['output_format']
if output_format == 'csv':
    import csv
    with open('result.csv', 'w', encoding='utf-8-sig', newline='') as target:
        writer = csv.DictWriter(target, fieldnames=columns)
        writer.writeheader()
        writer.writerows(result)
elif output_format == 'xlsx':
    from openpyxl import Workbook
    from openpyxl.cell import WriteOnlyCell
    workbook = Workbook(write_only=True)
    sheet = workbook.create_sheet('data')
    for row in [dict(zip(columns, columns)), *result]:
        cells = []
        for column in columns:
            value = row[column]
            if isinstance(value, int) and not isinstance(value, bool) and len(str(abs(value))) > 15:
                value = str(value)
            if isinstance(value, Decimal) and (len(value.as_tuple().digits) > 15 or
                    not Decimal(str(float(value))) == value):
                value = str(value)
            if isinstance(value, str) and len(value) > 32767:
                raise ValueError('Excel cells support at most 32767 characters; use CSV or JSON')
            cell = WriteOnlyCell(sheet, value=value)
            if isinstance(value, str):
                cell.data_type = 's'
            cells.append(cell)
        sheet.append(cells)
    workbook.save('result.xlsx')
if output_format:
    if os.path.getsize('result.' + output_format) > options['max_bytes']:
        raise ValueError('Export exceeds the configured byte limit')
